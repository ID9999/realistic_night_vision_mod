package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import org.joml.Matrix4f;
import com.mojang.blaze3d.shaders.Uniform;
import net.minecraftforge.fml.ModList;

/**
 * Optional Distant Horizons integration, via reflection on its API. Its far terrain is only in Minecraft's picture, not
 * in its depth buffer, where it looks like sky. Distant Horizons' own depth texture tells which pixels are terrain.
 */
public final class DistantHorizonsCompat {
   private static final int NONE = -1;
   private static boolean looked;
   private static boolean failed;
   private static Field renderProxy;
   private static Field configs;
   private static Method depthTexture;
   private static Method depthDirection;
   private static Field success;
   private static Field payload;
   private static Method depthRange;
   private static boolean reversed;
   private static boolean zeroToOne;

   private DistantHorizonsCompat() {
   }

   /** Tells the pass where the far terrain is. {@code fallback}: any texture, for when there is none. */
   static void apply(EffectInstance pass, java.util.function.IntSupplier fallback) {
      int texture = depthTexture();
      pass.setSampler("LodDepthSampler", texture > 0 ? () -> texture : fallback);
      Uniform mode = pass.getUniform("LodDepthMode");
      if (mode != null) {
         mode.set(texture > 0 ? (reversed ? 2.0F : 1.0F) : 0.0F);
      }
      if (texture > 0) {
         // Its clouds are in the same depth texture, above the build height: they belong to the sky.
         Minecraft minecraft = Minecraft.getInstance();
         boolean camera = DistantHorizonsCamera.known && minecraft.level != null;
         Matrix4f m = DistantHorizonsCamera.INVERSE;
         set(pass, "LodRowY", m.m01(), m.m11(), m.m21(), m.m31());
         set(pass, "LodRowW", m.m03(), m.m13(), m.m23(), m.m33());
         Uniform top = pass.getUniform("LodTop");
         if (top != null) {
            top.set(camera ? (float)(minecraft.level.getMaxBuildHeight() - minecraft.gameRenderer.getMainCamera().getPosition().y) : 1.0E9F);
         }
         Uniform zero = pass.getUniform("LodZeroToOne");
         if (zero != null) {
            zero.set(zeroToOne ? 1.0F : 0.0F);
         }
      }
   }

   private static void set(EffectInstance pass, String name, float x, float y, float z, float w) {
      Uniform uniform = pass.getUniform(name);
      if (uniform != null) {
         uniform.set(x, y, z, w);
      }
   }

   /** The GL id of the far terrain's depth texture, or -1. */
   private static int depthTexture() {
      if (!looked) {
         looked = true;
         find();
      }
      if (failed || renderProxy == null) {
         return NONE;
      }
      try {
         Object proxy = renderProxy.get(null);
         if (proxy == null || !rendering()) {
            return NONE;
         }
         Object result = depthTexture.invoke(proxy);
         if (result == null || !success.getBoolean(result) || !(payload.get(result) instanceof Integer id) || id <= 0) {
            return NONE;
         }
         zeroToOne = String.valueOf(depthRange.invoke(proxy)).startsWith("ZERO");
         reversed = String.valueOf(depthDirection.invoke(proxy)).contains("REVERSE");
         return id;
      } catch (java.lang.reflect.InvocationTargetException notReady) {
         return NONE; // its renderer isn't set up yet
      } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
         failed = true;
         RealisticNightVision.LOGGER.warn("[RNV] Distant Horizons API call failed; its far terrain is not darkened around the tubes", e);
         return NONE;
      }
   }

   /** Whether far terrain is drawn at all (its textures stay behind when it is switched off). */
   private static boolean rendering() throws ReflectiveOperationException {
      Object config = configs.get(null);
      if (config == null) {
         return true;
      }
      Object graphics = call(config, "com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig", "graphics");
      Object enabled = call(graphics, "com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig", "renderingEnabled");
      return !Boolean.FALSE.equals(call(enabled, "com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue", "getValue"));
   }

   /** Through the API's interface: its implementations are not public. */
   private static Object call(Object target, String type, String method) throws ReflectiveOperationException {
      return Class.forName(type).getMethod(method).invoke(target);
   }

   private static void find() {
      if (!ModList.get().isLoaded("distanthorizons")) {
         return;
      }
      try {
         Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
         Class<?> proxy = Class.forName("com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy");
         Class<?> result = Class.forName("com.seibel.distanthorizons.api.objects.DhApiResult");
         depthTexture = proxy.getMethod("getDhDepthTextureGlId");
         depthDirection = proxy.getMethod("getDepthDirection");
         depthRange = proxy.getMethod("getDepthRange");
         success = result.getField("success");
         payload = result.getField("payload");
         configs = delayed.getField("configs");
         DistantHorizonsCamera.register();
         renderProxy = delayed.getField("renderProxy");
         RealisticNightVision.LOGGER.info("[RNV] Distant Horizons detected; its far terrain gets the darkness too");
      } catch (ReflectiveOperationException | LinkageError e) {
         RealisticNightVision.LOGGER.warn("[RNV] This Distant Horizons version is not supported; its far terrain is not darkened around the tubes", e);
      }
   }
}
