package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Heat mask of the main view for the clip-on imager (PAS-29B ECOTI): where the hottest things are (warm bodies,
 * heat-giving blocks). Built right after the level is drawn (before the hand), at half resolution, from the world depth
 * with the same line-of-sight tests as the thermal scope. The night vision pass outlines it inside the clip-on's field.
 *
 * Uses its own small GL program and restores all GL state it touches.
 */
public final class HeatMask {
   private static final int MAX_SOURCES = 256;
   private static final float[] SOURCE_DATA = new float[MAX_SOURCES * 4];
   private static final FloatBuffer SOURCE_BUFFER = BufferUtils.createFloatBuffer(MAX_SOURCES * 4);
   private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

   private static boolean failed;
   private static int program;
   private static int vao;
   private static int texture;
   private static int framebuffer;
   private static int width;
   private static int height;
   private static boolean valid;
   private static long lastUsedMillis;
   private static int uDepth;
   private static int uInverseViewProjection;
   private static int uEntityCount;
   private static int uEntityMin;
   private static int uEntityMax;
   private static int uEntityHeat;
   private static int uSourceCount;
   private static int uSources;
   private static int uRegion;
   /** The clip-ons' fields (screen x, y, mode), one mask tile each, side by side. */
   private static float[][] fields = new float[0][];
   private static int fieldCount;
   /** Tiles in the mask texture (one per possible field). */
   public static final int TILES = com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS;
   private static long lastRefreshNanos;
   private static final long REFRESH_NANOS = 1_000_000_000L / 60L;
   /** Radius of the clip-on's field, as a fraction of the screen height (same as in night_vision.fsh). */
   public static final float FIELD_RADIUS = 0.143F;
   /** Clip-on sensor pixels across a field (the thermal scope's 288 rows). */
   private static final int SENSOR = 288;
   /** Fusion goggles' built-in thermal imager: a 640 x 512 sensor. */
   public static final int FUSION_WIDTH = 640;
   public static final int FUSION_HEIGHT = 512;
   /** The mask texture holds either the clip-ons' tiles (side by side) or the fusion imager's image. */
   public static final int TEXTURE_WIDTH = Math.max(SENSOR * com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS, FUSION_WIDTH);
   public static final int TEXTURE_HEIGHT = Math.max(SENSOR, FUSION_HEIGHT);
   private static boolean fusion;

   private HeatMask() {
   }

   /** The mask texture, valid for this frame, or -1. */
   public static int textureId() {
      return valid ? texture : -1;
   }

   /** Whether the clip-on was in use in the last few seconds (keeps the heat source scan running). */
   public static boolean recentlyUsed() {
      return System.currentTimeMillis() - lastUsedMillis < 3000L;
   }

   /** Frame start: the mask is only valid if rebuilt this frame. */
   public static void invalidate() {
      valid = false;
   }

   /** After the main view's level is drawn (before the hand): build the mask from its depth. */
   public static void build(Matrix4f modelView, Matrix4f projection, Vec3 camera, float partialTick, float[][] fields, int fieldCount, boolean fusion) {
      HeatMask.fields = fields;
      HeatMask.fieldCount = fieldCount;
      HeatMask.fusion = fusion;
      if (failed) {
         return;
      }
      lastUsedMillis = System.currentTimeMillis();
      // The clip-on's sensor refreshes at 60 Hz: in between, the last picture is shown again.
      long now = System.nanoTime();
      if (texture != 0 && now - lastRefreshNanos < REFRESH_NANOS) {
         valid = true;
         return;
      }
      lastRefreshNanos = now;
      try {
         render(modelView, projection, camera, partialTick);
         valid = true;
      } catch (RuntimeException e) {
         failed = true;
         RealisticNightVision.LOGGER.warn("[RNV] Clip-on heat mask failed, disabling it", e);
      }
   }

   private static void render(Matrix4f modelView, Matrix4f projection, Vec3 camera, float partialTick) {
      if (program == 0 && !createProgram()) {
         failed = true;
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      RenderTarget main = minecraft.getMainRenderTarget();
      int targetWidth = TEXTURE_WIDTH;
      int targetHeight = TEXTURE_HEIGHT;

      int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
      int[] prevViewport = new int[4];
      GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);
      int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
      int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      GL13.glActiveTexture(GL13.GL_TEXTURE0);
      int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      int[] prevUnits = ThermalScope.saveUnits();
      boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
      boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
      boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
      java.nio.ByteBuffer colorMask = BufferUtils.createByteBuffer(16);
      GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);

      try {
         Matrix4f viewProjection = projection.mul(modelView, new Matrix4f());
         int glass = GlassBlocks.draw(viewProjection, camera, main.width, main.height);
         ensureTarget(targetWidth, targetHeight);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
         GL11.glViewport(0, 0, targetWidth, targetHeight);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDepthMask(false);
         GL11.glColorMask(true, true, true, true);

         GL20.glUseProgram(program);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, main.getDepthTextureId());
         GL20.glUniform1i(uDepth, 0);
         ThermalScope.bindExtras(program, false, main.getColorTextureId(), glass);
         float heightToWidth = main.height / (float)Math.max(main.width, 1);
         Matrix4f inverse = new Matrix4f();
         projection.mul(modelView, inverse).invert();
         MATRIX.clear();
         inverse.get(MATRIX);
         GL20.glUniformMatrix4fv(uInverseViewProjection, false, MATRIX);

         Vec3 look = new Vec3(minecraft.gameRenderer.getMainCamera().getLookVector());
         int sources = HeatSources.collect(camera, look, SOURCE_DATA, MAX_SOURCES);
         if (sources > 0) {
            SOURCE_BUFFER.clear();
            SOURCE_BUFFER.put(SOURCE_DATA, 0, sources * 4).flip();
            GL20.glUniform4fv(uSources, SOURCE_BUFFER);
         }
         GL20.glUniform1i(uSourceCount, sources);
         GL20.glUniform1i(uEntityCount, ThermalScope.uploadEntities(camera, partialTick, uEntityMin, uEntityMax, uEntityHeat));

         GL30.glBindVertexArray(vao);
         // One tile per field: the field's box (half width / half height in fractions of the screen height).
         for (int i = 0; i < Math.min(fieldCount, TILES); i++) {
            float halfHeight = fields[i][4];
            float halfWidth = fields[i][3] * heightToWidth;
            if (fusion) {
               GL11.glViewport(0, 0, FUSION_WIDTH, FUSION_HEIGHT);
            } else {
               GL11.glViewport(i * SENSOR, 0, SENSOR, SENSOR);
            }
            GL20.glUniform4f(uRegion, fields[i][0] - halfWidth, fields[i][1] - halfHeight, 2.0F * halfWidth, 2.0F * halfHeight);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
         }
      } finally {
         GL30.glBindVertexArray(prevVao);
         GL20.glUseProgram(prevProgram);
         ThermalScope.restoreUnits(prevUnits);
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

   private static void setEnabled(int capability, boolean enabled) {
      if (enabled) {
         GL11.glEnable(capability);
      } else {
         GL11.glDisable(capability);
      }
   }

   private static void ensureTarget(int w, int h) {
      if (texture != 0 && width == w && height == h) {
         return;
      }
      if (texture == 0) {
         texture = GL11.glGenTextures();
         framebuffer = GL30.glGenFramebuffers();
      }
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
      // Nearest: every sensor pixel shows as a sharp block.
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
      GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
      GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
      width = w;
      height = h;
   }

   private static boolean createProgram() {
      program = ThermalScope.link(ThermalShaders.VERTEX, ThermalShaders.MASK_FRAGMENT);
      if (program == 0) {
         return false;
      }
      uDepth = GL20.glGetUniformLocation(program, "Depth");
      uInverseViewProjection = GL20.glGetUniformLocation(program, "InvViewProj");
      uEntityCount = GL20.glGetUniformLocation(program, "EntityCount");
      uEntityMin = GL20.glGetUniformLocation(program, "EntityMin");
      uEntityMax = GL20.glGetUniformLocation(program, "EntityMax");
      uEntityHeat = GL20.glGetUniformLocation(program, "EntityHeat");
      uSourceCount = GL20.glGetUniformLocation(program, "SourceCount");
      uSources = GL20.glGetUniformLocation(program, "Sources");
      uRegion = GL20.glGetUniformLocation(program, "Region");
      vao = GL30.glGenVertexArrays();
      RealisticNightVision.LOGGER.info("[RNV] Clip-on heat mask shader ready");
      return true;
   }
}
