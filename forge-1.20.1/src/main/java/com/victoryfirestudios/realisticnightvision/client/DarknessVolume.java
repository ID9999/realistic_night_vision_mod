package com.victoryfirestudios.realisticnightvision.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Reproduces the no-goggles environmental darkness around the goggle tubes.
 *
 * The lightmap darkening can't be left on while goggles are worn (the tube view is built from the same frame),
 * so the overlay pass darkens the naked-eye area itself. To match the lightmap exactly it needs the light level
 * behind every pixel: the world depth is captured before Minecraft clears it for the hand, each pixel's world
 * position is reconstructed from it, and block/sky light is looked up in a light volume around the player.
 */
public final class DarknessVolume {
   static final int SIZE_XZ = 96;
   static final int SIZE_Y = 64;
   static final int TILES_PER_ROW = 8;
   private static final int TEXTURE_WIDTH = SIZE_XZ * TILES_PER_ROW;
   private static final int TEXTURE_HEIGHT = SIZE_XZ * (SIZE_Y / TILES_PER_ROW);
   /** The volume is rebuilt over this many client ticks, then uploaded in one go. */
   private static final int TICKS_PER_REBUILD = 4;
   private static final int SLICES_PER_TICK = SIZE_Y / TICKS_PER_REBUILD;

   private static DynamicTexture texture;
   @Nullable
   private static RenderTarget sceneDepth;
   private static boolean depthCaptured;
   private static final Matrix4f INVERSE_VIEW_PROJECTION = new Matrix4f();
   private static Vec3 cameraPosition = Vec3.ZERO;
   private static float skyBrightness = 1.0F;

   // Volume currently on the GPU.
   private static boolean uploaded;
   private static int uploadedOriginX;
   private static int uploadedOriginY;
   private static int uploadedOriginZ;
   @Nullable
   private static ClientLevel uploadedLevel;

   // Volume being rebuilt.
   private static int buildOriginX;
   private static int buildOriginY;
   private static int buildOriginZ;
   private static int nextSlice = -1;
   @Nullable
   private static ClientLevel buildLevel;
   private static final Long2ObjectOpenHashMap<int[]> SKY_COLUMN_CACHE = new Long2ObjectOpenHashMap<>();

   private DarknessVolume() {
   }

   /** Whether the darkness around the tubes should currently be reproduced. */
   public static boolean shouldDarken(@Nullable ClientLevel level, @Nullable LocalPlayer player) {
      return level != null
         && player != null
         && EnvironmentalDarkness.supportsDimension(level)
         && !EnvironmentalDarkness.hasVisionEffect(player);
   }

   /** Client tick: rebuild a part of the light volume around the player. */
   public static void tick(boolean active) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer player = minecraft.player;
      if (!active || level == null || player == null) {
         nextSlice = -1;
         FarLampLight.reset();
         if (level != uploadedLevel) {
            uploaded = false;
         }
         return;
      }

      if (nextSlice < 0 || buildLevel != level) {
         BlockPos center = player.blockPosition();
         buildOriginX = center.getX() - SIZE_XZ / 2;
         buildOriginY = center.getY() - SIZE_Y / 2;
         buildOriginZ = center.getZ() - SIZE_XZ / 2;
         buildLevel = level;
         nextSlice = 0;
         SKY_COLUMN_CACHE.clear();
      }

      FarLampLight.tick(level, player.blockPosition());
      NativeImage pixels = texture().getPixels();
      int end = Math.min(SIZE_Y, nextSlice + SLICES_PER_TICK);
      for (int slice = nextSlice; slice < end; slice++) {
         buildSlice(level, pixels, slice);
      }
      nextSlice = end;

      if (nextSlice >= SIZE_Y) {
         texture().upload();
         uploaded = true;
         uploadedLevel = level;
         uploadedOriginX = buildOriginX;
         uploadedOriginY = buildOriginY;
         uploadedOriginZ = buildOriginZ;
         nextSlice = -1;
      }
   }

   private static void buildSlice(ClientLevel level, NativeImage pixels, int slice) {
      LayerLightEventListener blockLight = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
      LayerLightEventListener skyLight = level.getLightEngine().getLayerListener(LightLayer.SKY);
      int worldY = buildOriginY + slice;
      int tileX = (slice % TILES_PER_ROW) * SIZE_XZ;
      int tileY = (slice / TILES_PER_ROW) * SIZE_XZ;
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

      for (int dz = 0; dz < SIZE_XZ; ) {
         int worldZ = buildOriginZ + dz;
         int spanZ = Math.min(SIZE_XZ - dz, 16 - (worldZ & 15));
         for (int dx = 0; dx < SIZE_XZ; ) {
            int worldX = buildOriginX + dx;
            int spanX = Math.min(SIZE_XZ - dx, 16 - (worldX & 15));
            SectionPos section = SectionPos.of(SectionPos.blockToSectionCoord(worldX), SectionPos.blockToSectionCoord(worldY), SectionPos.blockToSectionCoord(worldZ));
            DataLayer blockData = blockLight.getDataLayerData(section);
            DataLayer skyData = skyLight.getDataLayerData(section);
            int[] skyColumns = skyData == null ? skyColumns(skyLight, section, pos) : null;
            int localY = worldY & 15;

            for (int z = 0; z < spanZ; z++) {
               int localZ = (worldZ + z) & 15;
               for (int x = 0; x < spanX; x++) {
                  int localX = (worldX + x) & 15;
                  int block = blockData == null ? 0 : blockData.get(localX, localY, localZ);
                  int sky = skyData != null ? skyData.get(localX, localY, localZ) : skyColumns[localZ << 4 | localX];
                  // ABGR: red = block light, green = sky light.
                  pixels.setPixelRGBA(tileX + dx + x, tileY + dz + z, 0xFF000000 | (sky * 17) << 8 | block * 17);
               }
            }
            dx += spanX;
         }
         dz += spanZ;
      }
   }

   /** Sections without sky-light data carry light straight down from above, so it is constant along y. */
   private static int[] skyColumns(LayerLightEventListener skyLight, SectionPos section, BlockPos.MutableBlockPos pos) {
      return SKY_COLUMN_CACHE.computeIfAbsent(section.asLong(), ignored -> {
         int[] columns = new int[256];
         for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
               columns[z << 4 | x] = skyLight.getLightValue(pos.set(section.minBlockX() + x, section.minBlockY(), section.minBlockZ() + z));
            }
         }
         return columns;
      });
   }

   /** After the level is drawn, before Minecraft clears depth for the hand: keep the world depth and camera. */
   public static void captureLevel(Matrix4f modelView, Matrix4f projection, Vec3 camera, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      RenderTarget main = minecraft.getMainRenderTarget();
      if (sceneDepth == null || sceneDepth.width != main.width || sceneDepth.height != main.height
         || sceneDepth.isStencilEnabled() != main.isStencilEnabled()) {
         if (sceneDepth != null) {
            sceneDepth.destroyBuffers();
         }
         sceneDepth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
         if (main.isStencilEnabled()) {
            sceneDepth.enableStencil();
         }
      }

      sceneDepth.copyDepthFrom(main);
      main.bindWrite(false);
      if (!ShaderPackCompat.isShaderPackInUse()) {
         // Zero the alpha channel right before the hand is drawn: afterwards it holds the hand's opacity, which the
         // focus blur uses to tell solid parts (blurred) from see-through sight glass (kept sharp). Vanilla rendering
         // never reads the main target's alpha, so this is invisible otherwise.
         RenderSystem.colorMask(false, false, false, true);
         RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
         RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
         RenderSystem.colorMask(true, true, true, true);
      }
      projection.mul(modelView, INVERSE_VIEW_PROJECTION).invert();
      cameraPosition = camera;
      ClientLevel level = minecraft.level;
      skyBrightness = level == null ? 1.0F : (level.getSkyFlashTime() > 0 ? 1.0F : level.getSkyDarken(partialTick));
      depthCaptured = true;
      capturedNanos = System.nanoTime();
   }

   private static long capturedNanos;

   /** Feed the near-focus blur pass (runs before the darkness pass in the same frame). */
   public static void applyFocus(EffectInstance pass) {
      boolean enabled = depthCaptured && sceneDepth != null;
      set(pass, "FocusEnabled", enabled ? 1.0F : 0.0F);
      set(pass, "BlurStrength", com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client().blur());
      if (enabled) {
         RenderTarget depth = sceneDepth;
         pass.setSampler("SceneDepthSampler", depth::getDepthTextureId);
         Uniform matrix = pass.getUniform("InvViewProj");
         if (matrix != null) {
            matrix.set(INVERSE_VIEW_PROJECTION);
         }
         set(pass, "HandDetect", ShaderPackCompat.isShaderPackInUse() ? 0.0F : 1.0F);
         // Light at the player's eyes, the same way the darkness works it out (sky light scaled by the sky's current
         // brightness, so ~0.2 at night): glow detection only applies in the dark.
         Minecraft minecraft = Minecraft.getInstance();
         float ambient = 0.0F;
         if (minecraft.level != null && minecraft.player != null) {
            BlockPos eyes = BlockPos.containing(minecraft.player.getEyePosition());
            float blockLight = minecraft.level.getBrightness(LightLayer.BLOCK, eyes) / 15.0F;
            float skyLight = minecraft.level.getBrightness(LightLayer.SKY, eyes) / 15.0F * skyBrightness;
            ambient = Math.max(blockLight, skyLight);
         }
         set(pass, "AmbientLight", ambient);
      }
      pass.markDirty();
   }

   /** The world's depth and camera for the night vision pass (how far away each pixel is). */
   public static void applySceneDepth(EffectInstance pass) {
      // Captured this frame (the darkness pass, which may run first, clears depthCaptured).
      boolean ready = sceneDepth != null && (depthCaptured || System.nanoTime() - capturedNanos < 100_000_000L);
      set(pass, "SceneDepthReady", ready ? 1.0F : 0.0F);
      RenderTarget depth = ready ? sceneDepth : Minecraft.getInstance().getMainRenderTarget();
      DistantHorizonsCompat.apply(pass, depth::getDepthTextureId);
      pass.setSampler("SceneDepthSampler", depth::getDepthTextureId);
      Uniform matrix = pass.getUniform("InvViewProj");
      if (matrix != null) {
         matrix.set(INVERSE_VIEW_PROJECTION);
      }
   }

   /** The direction (world axes) seen at a place on screen (-1..1). */
   static org.joml.Vector3f viewDirection(float x, float y) {
      // From the eye as drawn: the walking bob moves it, which matters a lot for points close by.
      org.joml.Vector4f point = INVERSE_VIEW_PROJECTION.transform(new org.joml.Vector4f(x, y, 0.5F, 1.0F));
      return new org.joml.Vector3f(point.x, point.y, point.z).div(point.w).sub(viewOrigin()).normalize();
   }

   /** Where the view is drawn from (relative to the camera's position; moved by the walking bob). */
   static org.joml.Vector3f viewOrigin() {
      org.joml.Vector4f eye = INVERSE_VIEW_PROJECTION.transform(new org.joml.Vector4f(0.0F, 0.0F, 1.0F, 0.0F));
      return new org.joml.Vector3f(eye.x, eye.y, eye.z).div(eye.w);
   }

   /** The light levels around the player, for passes that need how lit a point is (e.g. the weapon light). */
   public static void applyLightVolume(EffectInstance pass) {
      Minecraft minecraft = Minecraft.getInstance();
      boolean ready = uploaded && minecraft.level == uploadedLevel && cameraPosition != null;
      set(pass, "LightVolumeReady", ready ? 1.0F : 0.0F);
      pass.setSampler("LightVolumeSampler", ready ? texture()::getId : minecraft.getMainRenderTarget()::getDepthTextureId);
      if (ready) {
         set(pass, "CameraOffset",
            (float)(cameraPosition.x - uploadedOriginX), (float)(cameraPosition.y - uploadedOriginY), (float)(cameraPosition.z - uploadedOriginZ));
         set(pass, "SkyBrightness", skyBrightness);
      }
   }

   /** Feed the darkness pass. Called right before it runs. */
   public static void apply(EffectInstance pass) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      LocalPlayer player = minecraft.player;
      boolean enabled = depthCaptured && uploaded && sceneDepth != null && level == uploadedLevel && shouldDarken(level, player);
      depthCaptured = false;

      set(pass, "Enabled", enabled ? 1.0F : 0.0F);
      if (!enabled) {
         return;
      }
      set(pass, "HandDetect", ShaderPackCompat.isShaderPackInUse() ? 0.0F : 1.0F);
      RenderTarget depth = sceneDepth;
      // A thermal scope's display (exact pixels) is never darkened.
      int[] lens = ThermalLens.maskTextures();
      set(pass, "ThermalLensActive", lens != null ? 1.0F : 0.0F);
      pass.setSampler("ThermalLensSampler", lens != null ? () -> lens[0] : depth::getDepthTextureId);
      pass.setSampler("ThermalLensAltSampler", lens != null ? () -> lens[1] : depth::getDepthTextureId);
      pass.setSampler("SceneDepthSampler", depth::getDepthTextureId);
      pass.setSampler("LightVolumeSampler", texture()::getId);
      DistantHorizonsCompat.apply(pass, depth::getDepthTextureId);
      Uniform matrix = pass.getUniform("InvViewProj");
      if (matrix != null) {
         matrix.set(INVERSE_VIEW_PROJECTION);
      }
      set(pass, "CameraOffset",
         (float)(cameraPosition.x - uploadedOriginX), (float)(cameraPosition.y - uploadedOriginY), (float)(cameraPosition.z - uploadedOriginZ));
      set(pass, "SkyBrightness", skyBrightness);
      set(pass, "MinRetention", EnvironmentalDarkness.minRetention());
      set(pass, "WellLit", EnvironmentalDarkness.wellLit());
      // Beyond the volume: assume open sky and no block light (distant terrain is almost always outdoors).
      set(pass, "FarRetention", EnvironmentalDarkness.retention(0.0F, 15.0F, skyBrightness));
      // ... and lamp light far away, from the coarse grid.
      boolean far = FarLampLight.ready(level);
      set(pass, "FarLampReady", far ? 1.0F : 0.0F);
      pass.setSampler("FarLampSampler", far ? FarLampLight::textureId : depth::getDepthTextureId);
      if (far) {
         Vec3 cell = FarLampLight.cameraCell(cameraPosition);
         set(pass, "FarLampOffset", (float)cell.x, (float)cell.y, (float)cell.z);
      }
      // The hand is lit by the light at the player's eyes.
      BlockPos eyes = BlockPos.containing(player.getEyePosition());
      set(pass, "HandRetention", EnvironmentalDarkness.retention(
         level.getBrightness(LightLayer.BLOCK, eyes), level.getBrightness(LightLayer.SKY, eyes), skyBrightness));
      pass.markDirty();
   }

   /** The light volume's GPU texture id, or -1 while no current volume for this level is uploaded. */
   static int uploadedTextureId(@Nullable ClientLevel level) {
      return uploaded && level != null && level == uploadedLevel ? texture().getId() : -1;
   }

   /** World position of the uploaded volume's origin (its minimum corner). */
   static Vec3 uploadedOrigin() {
      return new Vec3(uploadedOriginX, uploadedOriginY, uploadedOriginZ);
   }

   private static DynamicTexture texture() {
      if (texture == null) {
         RenderSystem.assertOnRenderThread();
         texture = new DynamicTexture(TEXTURE_WIDTH, TEXTURE_HEIGHT, true);
         texture.setFilter(false, false);
      }
      return texture;
   }

   private static void set(EffectInstance pass, String name, float value) {
      Uniform uniform = pass.getUniform(name);
      if (uniform != null) {
         uniform.set(value);
      }
   }

   private static void set(EffectInstance pass, String name, float x, float y, float z) {
      Uniform uniform = pass.getUniform(name);
      if (uniform != null) {
         uniform.set(x, y, z);
      }
   }
}
