package com.victoryfirestudios.realisticnightvision;

import net.minecraft.util.Mth;

/** What the night vision image shows: blur and noise strength (0 = off .. 1) and single features on or off. */
public record NvgQuality(float blur, float noise, int features) {
   public enum Feature {
      SPARKLES, HALO, SOFTNESS, CONTRAST, AFTERGLOW, LASER_GLOW, BLEMISHES;

      public int bit() {
         return 1 << this.ordinal();
      }

      public String key() {
         return "screen.realisticnightvision.nvg_quality." + this.name().toLowerCase(java.util.Locale.ROOT);
      }
   }

   private static final int ALL = (1 << Feature.values().length) - 1;
   /** Without the costly parts (close-up blur, halo, contrast, glow). */
   public static final NvgQuality LOW = new NvgQuality(0.0F, 1.0F, Feature.SPARKLES.bit() | Feature.BLEMISHES.bit());
   public static final NvgQuality MEDIUM = new NvgQuality(0.0F, 1.0F, ALL & ~(Feature.CONTRAST.bit() | Feature.LASER_GLOW.bit()));
   /** Everything: the default. */
   public static final NvgQuality HIGH = new NvgQuality(1.0F, 1.0F, ALL);
   private static final NvgQuality[] PRESETS = {LOW, MEDIUM, HIGH};
   public static final int PRESET_COUNT = PRESETS.length;

   public NvgQuality {
      blur = unit(blur);
      noise = unit(noise);
      features &= ALL;
   }

   private static float unit(float value) {
      return Float.isFinite(value) ? Mth.clamp(value, 0.0F, 1.0F) : 1.0F;
   }

   public boolean has(Feature feature) {
      return (this.features & feature.bit()) != 0;
   }

   public NvgQuality toggled(Feature feature) {
      return new NvgQuality(this.blur, this.noise, this.features ^ feature.bit());
   }

   public NvgQuality withBlur(float value) {
      return new NvgQuality(value, this.noise, this.features);
   }

   public NvgQuality withNoise(float value) {
      return new NvgQuality(this.blur, value, this.features);
   }

   public static NvgQuality preset(int index) {
      return PRESETS[Mth.clamp(index, 0, PRESET_COUNT - 1)];
   }

   /** Which preset this is, or -1 (custom). */
   public int presetIndex() {
      for (int i = 0; i < PRESET_COUNT; i++) {
         if (PRESETS[i].equals(this)) {
            return i;
         }
      }
      return -1;
   }
}
