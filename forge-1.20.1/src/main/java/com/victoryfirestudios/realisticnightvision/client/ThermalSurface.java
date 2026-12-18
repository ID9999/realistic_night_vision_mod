package com.victoryfirestudios.realisticnightvision.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The bare terrain (colour and depth) as thermal imagers see it: copied right after the opaque blocks are drawn, so
 * without light beams, lasers, particles, flashlights and the like. One copy for the main view, one for a scope's view.
 * Not available with a shader pack (its colours are only worked out later).
 */
public final class ThermalSurface {
   private static final TextureTarget[] COPIES = new TextureTarget[2];
   private static final boolean[] READY = new boolean[2];
   private static final boolean[] CAPTURED = new boolean[2];

   private ThermalSurface() {
   }

   /** Start of a level's drawing: whatever was captured before is old. */
   public static void begin(boolean scope) {
      CAPTURED[scope ? 1 : 0] = false;
   }

   /** Opaque blocks are drawn: keep them. */
   public static void capture(boolean scope) {
      int i = scope ? 1 : 0;
      READY[i] = false;
      if (ShaderPackCompat.isShaderPackInUse()) {
         return;
      }
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      TextureTarget copy = COPIES[i];
      if (copy == null || copy.width != main.width || copy.height != main.height || copy.isStencilEnabled() != main.isStencilEnabled()) {
         if (copy != null) {
            copy.destroyBuffers();
         }
         copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
         if (main.isStencilEnabled()) {
            copy.enableStencil();
         }
         COPIES[i] = copy;
      }
      int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
      boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
      GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
      GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
         GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
      GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
      if (scissor) {
         GL11.glEnable(GL11.GL_SCISSOR_TEST);
      }
      CAPTURED[i] = true;
      READY[i] = true;
   }

   public static boolean ready(boolean scope) {
      return READY[scope ? 1 : 0] && CAPTURED[scope ? 1 : 0] && !ShaderPackCompat.isShaderPackInUse();
   }

   public static int colour(boolean scope) {
      TextureTarget copy = COPIES[scope ? 1 : 0];
      return copy == null ? 0 : copy.getColorTextureId();
   }

   public static int depth(boolean scope) {
      TextureTarget copy = COPIES[scope ? 1 : 0];
      return copy == null ? 0 : copy.getDepthTextureId();
   }

   /** Whether a thermal imager is in use: beams must not leave their depth behind then. */
   public static boolean active() {
      return (HeatMask.recentlyUsed() || ThermalScope.recentlyUsed()) && !ShaderPackCompat.isShaderPackInUse();
   }
}
