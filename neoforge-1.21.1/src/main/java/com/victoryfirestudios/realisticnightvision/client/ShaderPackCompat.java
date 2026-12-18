package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import java.lang.reflect.Method;
import javax.annotation.Nullable;

/**
 * Optional Iris integration, via reflection so Iris stays an optional dependency.
 *
 * Shader packs compute their own lighting and mostly ignore the vanilla lightmap, so the lightmap-based
 * environmental darkness has no effect while one is active. In that case the darkness is applied as a post effect.
 */
public final class ShaderPackCompat {
   private static boolean resolved;
   @Nullable
   private static Object irisApi;
   @Nullable
   private static Method isShaderPackInUse;

   private ShaderPackCompat() {
   }

   private static boolean sunPathFailed;
   @Nullable
   private static Method getPipelineManager;
   @Nullable
   private static Method getPipelineNullable;

   /**
    * The active shader pack's sun path tilt in degrees ("sunPathRotation", e.g. -40 in Complementary Unbound), or 0
    * without a shader pack. Iris tilts the sky by it, so the sun is not where vanilla would draw it.
    */
   public static float sunPathRotation() {
      if (sunPathFailed || !isShaderPackInUse()) {
         return 0.0F;
      }
      try {
         if (getPipelineManager == null) {
            getPipelineManager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
            getPipelineNullable = getPipelineManager.getReturnType().getMethod("getPipelineNullable");
         }
         Object pipeline = getPipelineNullable.invoke(getPipelineManager.invoke(null));
         return pipeline == null ? 0.0F : (Float)pipeline.getClass().getMethod("getSunPathRotation").invoke(pipeline);
      } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
         sunPathFailed = true;
         RealisticNightVision.LOGGER.warn("[RNV] Could not read the shader pack's sun path rotation", e);
         return 0.0F;
      }
   }

   public static boolean isShaderPackInUse() {
      if (!resolved) {
         resolved = true;
         try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisApi = api.getMethod("getInstance").invoke(null);
            isShaderPackInUse = api.getMethod("isShaderPackInUse");
            RealisticNightVision.LOGGER.info("[RNV] Iris detected; environmental darkness will follow shader packs");
         } catch (ClassNotFoundException ignored) {
            // Iris not installed.
         } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            RealisticNightVision.LOGGER.warn("[RNV] Could not access the Iris API; shader pack darkness disabled", e);
         }
      }

      if (irisApi == null || isShaderPackInUse == null) {
         return false;
      }
      try {
         return (Boolean)isShaderPackInUse.invoke(irisApi);
      } catch (ReflectiveOperationException | RuntimeException e) {
         irisApi = null;
         RealisticNightVision.LOGGER.warn("[RNV] Iris API call failed; shader pack darkness disabled", e);
         return false;
      }
   }
}
