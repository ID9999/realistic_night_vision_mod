package com.victoryfirestudios.realisticnightvision;

import net.minecraft.util.Mth;

public final class NightVisionRuntimeState {
   private static final float SMOOTHING = 0.16F;
   private static final float ILLUMINATION_SMOOTHING = 0.08F;

   private NightVisionRuntimeState() {
   }

   public static float normalizedAmbientLight(float rawBrightness) {
      return Mth.clamp(rawBrightness / 15.0F, 0.0F, 1.0F);
   }

   public static float normalizedIllumination(float blockLight, float skyLight, float skyBrightness) {
      return Math.max(normalizedAmbientLight(blockLight), normalizedAmbientLight(skyLight) * Mth.clamp(skyBrightness, 0.0F, 1.0F));
   }

   /** At full night, sky light counts this much for the tube noise (1.0 = vanilla). Lower = noisier outdoors at night. */
   public static final float NIGHT_SKY_NOISE_FACTOR = 0.5F;
   /** {@code Level.getSkyDarken(float)} ranges from this at night up to 1.0 at noon. */
   private static final float NIGHT_SKY_DARKEN = 0.2F;

   /** Scale for sky light in the noise level: {@link #NIGHT_SKY_NOISE_FACTOR} at night, 1.0 by day, smooth in between. */
   public static float nightSkyNoiseFactor(float skyDarken) {
      float dayness = Mth.clamp((skyDarken - NIGHT_SKY_DARKEN) / (1.0F - NIGHT_SKY_DARKEN), 0.0F, 1.0F);
      return Mth.lerp(dayness, NIGHT_SKY_NOISE_FACTOR, 1.0F);
   }

   public static float smoothValue(float current, float target) {
      return Mth.lerp(0.16F, current, target);
   }

   public static float smoothIllumination(float current, float target) {
      return Mth.lerp(0.08F, current, target);
   }
}
