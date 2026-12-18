package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Measured specs of one image intensifier tube, stored on the tube item: figure of merit (resolution x SNR), centre
 * resolution (lp/mm), signal-to-noise ratio, luminous gain (fL/fc), halo (mm) and the grade it was calibrated to (-1:
 * a standard tube from before calibration existed).
 *
 * <p>How the specs show in the image (scaled for a game, where the screen, not the tube, limits sharpness): a lower SNR
 * means more scintillation noise, a lower gain a darker image in deep darkness, a lower resolution a softer image and a
 * larger halo a bigger glow around bright lights.
 */
public record TubeSpecs(int fom, int resolution, float snr, int gain, float halo, int grade) {
   /** Tubes without measured specs: an ordinary mid-grade Gen 3 tube. */
   public static final TubeSpecs STANDARD = new TubeSpecs(1792, 64, 28.0F, 40000, 1.0F, -1);
   private static final String KEY = "RnvTubeSpecs";
   /** The image without any spec scaling looks like a tube of about this SNR / gain. */
   private static final float BASE_SNR = 31.0F;
   private static final float BASE_GAIN = 37500.0F;

   public static boolean has(ItemStack tube) {
      CustomData data = tube.get(DataComponents.CUSTOM_DATA);
      return data != null && data.contains(KEY);
   }

   public static TubeSpecs of(ItemStack tube) {
      CustomData data = tube.get(DataComponents.CUSTOM_DATA);
      if (data == null || !data.contains(KEY)) {
         return STANDARD;
      }
      CompoundTag tag = data.copyTag().getCompound(KEY);
      return new TubeSpecs(
         tag.getInt("Fom"), Math.max(1, tag.getInt("Resolution")), Math.max(1.0F, tag.getFloat("Snr")), Math.max(1000, tag.getInt("Gain")),
         tag.getFloat("Halo"), tag.contains("Grade") ? tag.getInt("Grade") : -1
      );
   }

   public void store(ItemStack tube) {
      CompoundTag tag = new CompoundTag();
      tag.putInt("Fom", this.fom);
      tag.putInt("Resolution", this.resolution);
      tag.putFloat("Snr", this.snr);
      tag.putInt("Gain", this.gain);
      tag.putFloat("Halo", this.halo);
      tag.putInt("Grade", this.grade);
      CustomData.update(DataComponents.CUSTOM_DATA, tube, root -> root.put(KEY, tag));
   }

   /** Noise strength relative to the unscaled image (more noise at low SNR). */
   public float noiseScale() {
      return (float)Math.min(4.0, Math.pow(BASE_SNR / this.snr, 2.0));
   }

   /** Amplification relative to the unscaled image. */
   public float gainScale() {
      return this.gain / BASE_GAIN;
   }

   /** Softness of the image, 0 (sharp) to ~1 (soft Gen 2 tube). */
   public float softness() {
      return Mth.clamp(72.0F / this.resolution - 0.9F, 0.0F, 1.0F);
   }
}
