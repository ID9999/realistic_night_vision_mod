package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import java.lang.reflect.Field;
import javax.annotation.Nullable;

/**
 * Exactly which screen pixels show a thermal scope's display. The thermal image is a screen of its own: it doesn't get
 * darker in the dark, so the environmental darkness leaves those pixels alone.
 *
 * <p>With a shader pack (the only case the darkness is a post effect), Point Blank draws its scope view into a spare
 * Iris colour buffer ("aux" target) and its patched final pass shows that buffer wherever its alpha is above 0. That
 * buffer's alpha is therefore exactly the scope lens on screen. Which buffer it is gets noted when Point Blank picks it
 * (see the mixin); the textures are looked up in Iris by reflection.
 */
public final class ThermalLens {
   private static volatile int auxIndex = -1;
   private static boolean failed;
   private static boolean logged;

   private ThermalLens() {
   }

   /** Point Blank picked colour buffer {@code index} for its scope view (-1: none). */
   public static void noteAuxIndex(int index) {
      auxIndex = index;
      logged = false;
   }

   /**
    * The scope buffer's two textures (main, alt), or null while no thermal scope is shown or it can't be found (no
    * shader pack, or Point Blank's Iris integration off).
    */
   @Nullable
   public static int[] maskTextures() {
      int index = auxIndex;
      if (failed || index < 0 || !ThermalScope.recentlyShown()) {
         return null;
      }
      try {
         Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
         Object manager = iris.getMethod("getPipelineManager").invoke(null);
         Object pipeline = manager.getClass().getMethod("getPipelineNullable").invoke(manager);
         Object renderTargets = pipeline == null ? null : fieldOfType(pipeline, "net.irisshaders.iris.targets.RenderTargets");
         if (renderTargets == null) {
            return null;
         }
         Object target = renderTargets.getClass().getMethod("get", int.class).invoke(renderTargets, index);
         if (target == null) {
            return null;
         }
         int main = (Integer)target.getClass().getMethod("getMainTexture").invoke(target);
         int alt = (Integer)target.getClass().getMethod("getAltTexture").invoke(target);
         if (!logged) {
            logged = true;
            RealisticNightVision.LOGGER.info("[RNV] Thermal lens: using Point Blank's scope buffer colortex{} (textures {}, {})", index, main, alt);
         }
         return new int[]{main, alt};
      } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
         failed = true;
         RealisticNightVision.LOGGER.warn("[RNV] Could not find Point Blank's scope buffer; thermal scopes stay affected by the darkness", e);
         return null;
      }
   }

   @Nullable
   private static Object fieldOfType(Object owner, String typeName) throws IllegalAccessException {
      for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
         for (Field field : type.getDeclaredFields()) {
            if (field.getType().getName().equals(typeName)) {
               field.setAccessible(true);
               return field.get(owner);
            }
         }
      }
      return null;
   }
}
