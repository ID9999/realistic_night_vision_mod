package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Thermal (white hot) image for Point Blank scopes in the attachment group {@code thermal_sight}.
 *
 * Point Blank renders a magnified scope's view into its own render target (a second, zoomed world render) and draws
 * that onto the scope lens. Right after that render, the image is turned into a thermal picture in place: living
 * things are hot (white), light sources hot, sunlit / lit surfaces a little warmer, the rest of the world cool and the
 * sky cold (black). Heat of living things comes from their bounding boxes: each pixel's world position is rebuilt from
 * the scope render's depth and checked against them, so walls still hide what is behind them.
 *
 * Uses its own small GL program and restores every bit of GL state it touches, so it can't disturb the game or a
 * shader pack. Does nothing without Point Blank.
 */
public final class ThermalScope {
   private static final String THERMAL_GROUP = "thermal_sight";
   private static final int MAX_ENTITIES = 128;
   private static final double MAX_ENTITY_DISTANCE = 512.0;
   private static final float HEAT_WARM_BLOODED = 0.97F;
   /** Undead are a little cooler than warm-blooded mobs, but every mob gives off heat (above the clip-on's 0.7). */
   private static final float HEAT_UNDEAD = 0.85F;
   private static final float HEAT_BURNING = 1.0F;

   private static boolean inAuxPass;
   private static boolean thermalPass;
   private static boolean matricesCaptured;
   private static final Matrix4f INVERSE_VIEW_PROJECTION = new Matrix4f();
   private static Vec3 camera = Vec3.ZERO;
   private static float partialTick;

   private static boolean failed;
   private static int program = -1;
   private static int vao;
   private static int copyFramebuffer;
   private static int copyTexture;
   private static int copyWidth;
   /** The thermal picture last shown; the display refreshes at 60 Hz and shows it again in between. */
   private static int heldTexture;
   private static int heldFramebuffer;
   private static boolean heldValid;
   private static long lastRefreshNanos;
   private static final long REFRESH_NANOS = 1_000_000_000L / 30L;
   private static int copyHeight;
   private static int uScene;
   private static int uDepth;
   private static int uInverseViewProjection;
   private static int uEntityCount;
   private static int uEntityMin;
   private static int uEntityMax;
   private static int uEntityHeat;
   private static int uSize;
   private static int uSeed;
   private static int uEnvironment;
   private static int uSources;
   private static int uSourceCount;
   private static int uSensor;
   private static final int MAX_SOURCES = 256;
   private static final float[] SOURCE_DATA = new float[MAX_SOURCES * 4];
   private static final FloatBuffer SOURCE_BUFFER = BufferUtils.createFloatBuffer(MAX_SOURCES * 4);
   /** Sensor resolution of a typical thermal scope (rows fill the scope view's height). */
   private static final float SENSOR_WIDTH = 384.0F;
   private static final float SENSOR_HEIGHT = 288.0F;
   private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
   private static final FloatBuffer MINS = BufferUtils.createFloatBuffer(MAX_ENTITIES * 3);
   private static final FloatBuffer MAXS = BufferUtils.createFloatBuffer(MAX_ENTITIES * 3);
   private static final FloatBuffer HEATS = BufferUtils.createFloatBuffer(MAX_ENTITIES);

   @Nullable
   private static Method getSelectedPip;
   private static boolean reflectionFailed;

   private ThermalScope() {
   }

   /** Point Blank starts rendering a scope's magnified view. */
   public static void beginAuxPass() {
      inAuxPass = true;
      matricesCaptured = false;
      thermalPass = usesThermalScope();
      if (thermalPass) {
         lastUsedMillis = System.currentTimeMillis();
      }
   }

   private static long lastUsedMillis;
   private static float projectionM11 = 1.0F;
   private static int uPixelAngle;

   /** Whether a thermal scope was looked through in the last few seconds (keeps the light volume current). */
   public static boolean recentlyUsed() {
      return System.currentTimeMillis() - lastUsedMillis < 3000L;
   }

   private static long lastShownNanos;

   /** Whether a thermal scope's picture is being shown right now (made within the last few frames). */
   public static boolean recentlyShown() {
      return !failed && System.nanoTime() - lastShownNanos < 200_000_000L;
   }

   /** Whether Point Blank is currently rendering a scope's magnified view (any scope). */
   public static boolean isAuxPass() {
      return inAuxPass;
   }

   public static boolean isThermalAuxPass() {
      return inAuxPass && thermalPass;
   }

   /** After the scope view's level is drawn: keep its camera, to rebuild world positions from its depth. */
   public static void captureLevel(Matrix4f modelView, Matrix4f projection, Vec3 cameraPosition, float tick) {
      // The projection actually used for drawing the scope view: Point Blank zooms it, and the event's matrix may be
      // a different (wider culling) one - rebuilt positions then drift further off the further away they are.
      Matrix4f drawn = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
      // Only a real perspective projection will do; otherwise keep the event's.
      Matrix4f used = Math.abs(drawn.m23()) > 0.5F && drawn.m11() > 0.01F ? drawn : projection;
      used.mul(modelView, INVERSE_VIEW_PROJECTION).invert();
      projectionM11 = used.m11();
      camera = cameraPosition;
      partialTick = tick;
      matricesCaptured = true;
   }

   /** Point Blank finished rendering the scope's magnified view into {@code target}. */
   public static void endAuxPass(@Nullable RenderTarget target) {
      boolean apply = thermalPass && matricesCaptured && target != null;
      inAuxPass = false;
      thermalPass = false;
      matricesCaptured = false;
      if (apply && !failed) {
         lastShownNanos = System.nanoTime();
         try {
            apply(target);
         } catch (RuntimeException e) {
            failed = true;
            RealisticNightVision.LOGGER.warn("[RNV] Thermal scope image failed, disabling it", e);
         }
      }
   }

   private static boolean usesThermalScope() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || reflectionFailed) {
         return false;
      }
      try {
         if (getSelectedPip == null) {
            getSelectedPip = Class.forName("com.vicmatskiv.pointblank.feature.PipFeature").getMethod("getSelected", ItemStack.class);
         }
         Object feature = getSelectedPip.invoke(null, minecraft.player.getMainHandItem());
         if (feature == null) {
            return false;
         }
         Object owner = feature.getClass().getMethod("getOwner").invoke(feature);
         if (owner == null) {
            return false;
         }
         return owner.getClass().getMethod("getGroups").invoke(owner) instanceof Collection<?> groups && groups.contains(THERMAL_GROUP);
      } catch (ReflectiveOperationException | RuntimeException e) {
         reflectionFailed = true;
         RealisticNightVision.LOGGER.warn("[RNV] Could not read Point Blank's selected scope, thermal scopes disabled", e);
         return false;
      }
   }

   private static void apply(RenderTarget target) {
      if (program < 0 && !createProgram()) {
         failed = true;
         return;
      }
      int width = target.width;
      int height = target.height;

      // Save every bit of state touched below.
      int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
      int[] prevViewport = new int[4];
      GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);
      int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
      int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      GL13.glActiveTexture(GL13.GL_TEXTURE0);
      int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      GL13.glActiveTexture(GL13.GL_TEXTURE1);
      int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      GL13.glActiveTexture(GL13.GL_TEXTURE2);
      int[] prevUnits = saveUnits();
      GL13.glActiveTexture(GL13.GL_TEXTURE2);
      int prevTex2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
      boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
      java.nio.ByteBuffer colorMask = BufferUtils.createByteBuffer(16);
      GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);

      try {
         ensureCopy(width, height);
         // The thermal display refreshes at 60 Hz: in between, the last thermal picture is shown again.
         long now = System.nanoTime();
         if (heldValid && now - lastRefreshNanos < REFRESH_NANOS) {
            showHeld(target, width, height);
            return;
         }
         lastRefreshNanos = now;
         heldValid = true;
         // Copy the scope image, draw the thermal picture from it, then show that over the original.
         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
         GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyFramebuffer);
         GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

         // The glass in view, then the picture itself.
         int glass = GlassBlocks.draw(new Matrix4f(INVERSE_VIEW_PROJECTION).invert(), camera, width, height);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, heldFramebuffer);
         GL11.glViewport(0, 0, width, height);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDepthMask(false);
         GL11.glColorMask(true, true, true, true);

         GL20.glUseProgram(program);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexture);
         GL13.glActiveTexture(GL13.GL_TEXTURE1);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, target.getDepthTextureId());
         // Heat-giving blocks (torches, fire, lava ...) at any distance.
         Minecraft minecraft = Minecraft.getInstance();
         Vec3 look = new Vec3(minecraft.gameRenderer.getMainCamera().getLookVector());
         int sources = HeatSources.collect(camera, look, SOURCE_DATA, MAX_SOURCES);
         if (sources > 0) {
            SOURCE_BUFFER.clear();
            SOURCE_BUFFER.put(SOURCE_DATA, 0, sources * 4).flip();
            GL20.glUniform4fv(uSources, SOURCE_BUFFER);
         }
         GL20.glUniform1i(uSourceCount, sources);
         GL20.glUniform2f(uSensor, SENSOR_WIDTH, SENSOR_HEIGHT);
         GL20.glUniform1f(uEnvironment, environmentWarmth(minecraft));
         bindExtras(program, true, copyTexture, glass);
         GL20.glUniform1i(uDepth, 1);
         MATRIX.clear();
         INVERSE_VIEW_PROJECTION.get(MATRIX);
         GL20.glUniformMatrix4fv(uInverseViewProjection, false, MATRIX);
         GL20.glUniform2f(uSize, width, height);
         // tan(fov/2) = 1 / m11, so one pixel spans about (2 / m11) / height radians.
         GL20.glUniform1f(uPixelAngle, (2.0F / Math.max(projectionM11, 0.01F)) / height);
         GL20.glUniform1f(uSeed, (float)(System.nanoTime() / 33_000_000L % 100_000L));
         int count = uploadEntities();
         GL20.glUniform1i(uEntityCount, count);
         GL30.glBindVertexArray(vao);
         GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
         showHeld(target, width, height);
      } finally {
         GL30.glBindVertexArray(prevVao);
         GL20.glUseProgram(prevProgram);
         restoreUnits(prevUnits);
         GL13.glActiveTexture(GL13.GL_TEXTURE2);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
         GL13.glActiveTexture(GL13.GL_TEXTURE1);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
         GL13.glActiveTexture(prevActive);
         setEnabled(GL11.GL_DEPTH_TEST, depthTest);
         setEnabled(GL11.GL_BLEND, blend);
         setEnabled(GL11.GL_CULL_FACE, cull);
         setEnabled(GL11.GL_STENCIL_TEST, stencil);
         setEnabled(GL11.GL_SCISSOR_TEST, scissor);
         GL11.glDepthMask(depthMask);
         GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0, colorMask.get(2) != 0, colorMask.get(3) != 0);
         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
         GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
         GL11.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
      }
   }

   /**
    * How warm the surroundings are: the sun warms the ground by day (cooler at night), and hot biomes (desert,
    * badlands, savanna, the Nether) are warmer than cold ones (snow, mountains, taiga).
    */
   private static float environmentWarmth(Minecraft minecraft) {
      if (minecraft.level == null) {
         return 0.0F;
      }
      // 0.2 at night .. 1 at noon (same as the darkness uses); dimensions without a day count as day.
      float sky = minecraft.level.dimensionType().hasSkyLight() ? minecraft.level.getSkyDarken(partialTick) : 1.0F;
      float day = net.minecraft.util.Mth.clamp((sky - 0.2F) / 0.8F, 0.0F, 1.0F);
      float temperature = minecraft.level.getBiome(BlockPos.containing(camera)).value().getBaseTemperature();
      // Temperate (plains ~0.8) is neutral; desert 2.0 -> +0.12, snowy 0.0 -> -0.08.
      float biome = net.minecraft.util.Mth.clamp((temperature - 0.8F) * 0.1F, -0.1F, 0.12F);
      return DAY_WARMTH * day + biome;
   }

   private static final float DAY_WARMTH = 0.1F;

   /** The surroundings' warmth (as the scope sees it) where the player is now, for other thermal imagers. */
   public static float environmentWarmthNow() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return 0.0F;
      }
      float sky = minecraft.level.dimensionType().hasSkyLight() ? minecraft.level.getSkyDarken(1.0F) : 1.0F;
      float day = net.minecraft.util.Mth.clamp((sky - 0.2F) / 0.8F, 0.0F, 1.0F);
      float temperature = minecraft.level.getBiome(minecraft.gameRenderer.getMainCamera().getBlockPosition()).value().getBaseTemperature();
      float biome = net.minecraft.util.Mth.clamp((temperature - 0.8F) * 0.1F, -0.1F, 0.12F);
      return DAY_WARMTH * day + biome;
   }

   /** Binds the terrain copy and the glass depth (texture units 3..6) for a thermal program; see {@link ThermalShaders}. */
   static void bindExtras(int program, boolean scope, int scene, int glass) {
      boolean surface = ThermalSurface.ready(scope);
      int[] textures = {scene, surface ? ThermalSurface.depth(scope) : scene, glass != 0 ? glass : scene, surface ? ThermalSurface.colour(scope) : scene};
      String[] names = {"Scene", "SurfaceDepth", "GlassDepth", "Surface"};
      for (int i = 0; i < 4; i++) {
         GL13.glActiveTexture(GL13.GL_TEXTURE3 + i);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
         GL20.glUniform1i(GL20.glGetUniformLocation(program, names[i]), 3 + i);
      }
      GL20.glUniform1f(GL20.glGetUniformLocation(program, "SurfaceReady"), surface ? 1.0F : 0.0F);
      GL20.glUniform1f(GL20.glGetUniformLocation(program, "GlassReady"), glass != 0 ? 1.0F : 0.0F);
      GL13.glActiveTexture(GL13.GL_TEXTURE0);
   }

   /** The textures bound to units 3..6, to be given back with {@link #restoreUnits}. */
   static int[] saveUnits() {
      int[] saved = new int[4];
      for (int i = 0; i < 4; i++) {
         GL13.glActiveTexture(GL13.GL_TEXTURE3 + i);
         saved[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      }
      GL13.glActiveTexture(GL13.GL_TEXTURE0);
      return saved;
   }

   static void restoreUnits(int[] saved) {
      for (int i = 0; i < 4; i++) {
         GL13.glActiveTexture(GL13.GL_TEXTURE3 + i);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, saved[i]);
      }
   }

   private static void setEnabled(int capability, boolean enabled) {
      if (enabled) {
         GL11.glEnable(capability);
      } else {
         GL11.glDisable(capability);
      }
   }

   /** Living things near the camera, as camera-relative boxes with a heat value; returns how many. */
   private static int uploadEntities() {
      return uploadEntities(camera, partialTick, uEntityMin, uEntityMax, uEntityHeat);
   }

   /** Uploads the creatures around {@code camera} to the current program's uniforms; returns how many. */
   static int uploadEntities(Vec3 camera, float partialTick, int locationMin, int locationMax, int locationHeat) {
      Minecraft minecraft = Minecraft.getInstance();
      MINS.clear();
      MAXS.clear();
      HEATS.clear();
      if (minecraft.level == null) {
         MINS.flip();
         MAXS.flip();
         HEATS.flip();
         return 0;
      }
      List<LivingEntity> living = new ArrayList<>();
      for (Entity entity : minecraft.level.entitiesForRendering()) {
         // Every mob (armour stands are "living" too, but no mob).
         if (entity instanceof LivingEntity livingEntity && !(entity instanceof net.minecraft.world.entity.decoration.ArmorStand)
            && entity != minecraft.getCameraEntity() && !entity.isInvisible()
            && entity.position().distanceToSqr(camera) < MAX_ENTITY_DISTANCE * MAX_ENTITY_DISTANCE) {
            living.add(livingEntity);
         }
      }
      // Creatures in the scope's line of sight first (then nearer ones), so a crowd nearby can't push the distant
      // target out of the list.
      Vec3 look = new Vec3(minecraft.gameRenderer.getMainCamera().getLookVector());
      living.sort(Comparator.comparingDouble(entity -> {
         Vec3 to = entity.getBoundingBox().getCenter().subtract(camera);
         double distance = to.length();
         double facing = distance > 0.001 ? to.dot(look) / distance : 1.0;
         return distance * (2.0 - facing) * (facing > 0.95 ? 0.05 : 1.0);
      }));
      int count = Math.min(living.size(), MAX_ENTITIES);
      for (int i = 0; i < count; i++) {
         LivingEntity entity = living.get(i);
         Vec3 lerped = entity.getPosition(partialTick);
         AABB box = entity.getBoundingBox().move(lerped.subtract(entity.position())).inflate(0.06, 0.0, 0.06);
         MINS.put((float)(box.minX - camera.x)).put((float)(box.minY + 0.02 - camera.y)).put((float)(box.minZ - camera.z));
         MAXS.put((float)(box.maxX - camera.x)).put((float)(box.maxY + 0.04 - camera.y)).put((float)(box.maxZ - camera.z));
         float heat = entity.isOnFire() ? HEAT_BURNING : entity.getMobType() == net.minecraft.world.entity.MobType.UNDEAD ? HEAT_UNDEAD : HEAT_WARM_BLOODED;
         HEATS.put(heat);
      }
      MINS.flip();
      MAXS.flip();
      HEATS.flip();
      if (count > 0) {
         GL20.glUniform3fv(locationMin, MINS);
         GL20.glUniform3fv(locationMax, MAXS);
         GL20.glUniform1fv(locationHeat, HEATS);
      }
      return count;
   }

   /** Puts the held thermal picture over Point Blank's scope image. */
   private static void showHeld(RenderTarget target, int width, int height) {
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, heldFramebuffer);
      GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
      GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
   }

   private static void ensureCopy(int width, int height) {
      if (copyTexture != 0 && copyWidth == width && copyHeight == height) {
         return;
      }
      if (copyTexture == 0) {
         copyTexture = GL11.glGenTextures();
         copyFramebuffer = GL30.glGenFramebuffers();
         heldTexture = GL11.glGenTextures();
         heldFramebuffer = GL30.glGenFramebuffers();
      }
      heldValid = false;
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, heldTexture);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
      GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, heldFramebuffer);
      GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, heldTexture, 0);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexture);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL14.GL_MIRRORED_REPEAT);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL14.GL_MIRRORED_REPEAT);
      GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, copyFramebuffer);
      GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, copyTexture, 0);
      copyWidth = width;
      copyHeight = height;
   }

   private static boolean createProgram() {
      int vertex = compile(GL20.GL_VERTEX_SHADER, ThermalShaders.VERTEX);
      int fragment = compile(GL20.GL_FRAGMENT_SHADER, ThermalShaders.FRAGMENT);
      if (vertex == 0 || fragment == 0) {
         return false;
      }
      int linked = GL20.glCreateProgram();
      GL20.glAttachShader(linked, vertex);
      GL20.glAttachShader(linked, fragment);
      GL20.glLinkProgram(linked);
      GL20.glDeleteShader(vertex);
      GL20.glDeleteShader(fragment);
      if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
         RealisticNightVision.LOGGER.warn("[RNV] Thermal shader failed to link: {}", GL20.glGetProgramInfoLog(linked));
         GL20.glDeleteProgram(linked);
         return false;
      }
      program = linked;
      uScene = GL20.glGetUniformLocation(program, "Scene");
      uDepth = GL20.glGetUniformLocation(program, "Depth");
      uInverseViewProjection = GL20.glGetUniformLocation(program, "InvViewProj");
      uEntityCount = GL20.glGetUniformLocation(program, "EntityCount");
      uEntityMin = GL20.glGetUniformLocation(program, "EntityMin");
      uEntityMax = GL20.glGetUniformLocation(program, "EntityMax");
      uEntityHeat = GL20.glGetUniformLocation(program, "EntityHeat");
      uSize = GL20.glGetUniformLocation(program, "Size");
      uSeed = GL20.glGetUniformLocation(program, "Seed");
      uEnvironment = GL20.glGetUniformLocation(program, "Environment");
      uSources = GL20.glGetUniformLocation(program, "Sources");
      uSourceCount = GL20.glGetUniformLocation(program, "SourceCount");
      uSensor = GL20.glGetUniformLocation(program, "Sensor");
      uPixelAngle = GL20.glGetUniformLocation(program, "PixelAngle");
      vao = GL30.glGenVertexArrays();
      RealisticNightVision.LOGGER.info("[RNV] Thermal scope shader ready");
      return true;
   }

   /** Compiles and links a program from the two sources; 0 on failure (logged). */
   static int link(String vertexSource, String fragmentSource) {
      int vertex = compile(GL20.GL_VERTEX_SHADER, vertexSource);
      int fragment = compile(GL20.GL_FRAGMENT_SHADER, fragmentSource);
      if (vertex == 0 || fragment == 0) {
         return 0;
      }
      int linked = GL20.glCreateProgram();
      GL20.glAttachShader(linked, vertex);
      GL20.glAttachShader(linked, fragment);
      GL20.glLinkProgram(linked);
      GL20.glDeleteShader(vertex);
      GL20.glDeleteShader(fragment);
      if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
         RealisticNightVision.LOGGER.warn("[RNV] Thermal shader failed to link: {}", GL20.glGetProgramInfoLog(linked));
         GL20.glDeleteProgram(linked);
         return 0;
      }
      return linked;
   }

   private static int compile(int type, String source) {
      int shader = GL20.glCreateShader(type);
      GL20.glShaderSource(shader, source);
      GL20.glCompileShader(shader);
      if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
         RealisticNightVision.LOGGER.warn("[RNV] Thermal shader failed to compile: {}", GL20.glGetShaderInfoLog(shader));
         GL20.glDeleteShader(shader);
         return 0;
      }
      return shader;
   }
}
