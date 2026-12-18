package com.victoryfirestudios.realisticnightvision;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Spec grades an unfinished tube can be calibrated to (in the tube calibrator). Like real tubes, the outcome within a
 * grade is a little random: figure of merit (FOM = resolution x SNR), gain and halo vary from tube to tube. Ranges follow
 * published tube data (Gen 2 / Gen 2+ commercial tubes, the US Army OMNI contract generations, and today's high-end
 * filmless tubes); the OMNI names are approximate equivalents.
 */
public enum TubeGrade {
   GEN_2("gen2", 600, 900, 20000, 35000, 36, 45, 1.40F, 1.80F, 1, 0),
   GEN_2_PLUS("gen2plus", 900, 1200, 25000, 35000, 45, 57, 1.20F, 1.50F, 1, 2),
   OMNI_III("omni3", 1200, 1400, 35000, 40000, 51, 64, 1.10F, 1.30F, 2, 0),
   OMNI_V("omni5", 1400, 1600, 35000, 40000, 57, 64, 1.00F, 1.25F, 2, 3),
   OMNI_VI("omni6", 1600, 1800, 35000, 45000, 60, 68, 0.90F, 1.15F, 3, 2),
   OMNI_VII("omni7", 1800, 2000, 40000, 50000, 64, 68, 0.85F, 1.10F, 4, 0),
   OMNI_VIII("omni8", 2000, 2200, 45000, 50000, 64, 72, 0.80F, 1.00F, 4, 4),
   OMNI_IX("omni9", 2200, 2400, 45000, 55000, 64, 72, 0.75F, 0.95F, 5, 4),
   HIGH_SPEC("high", 2400, 2600, 50000, 55000, 68, 72, 0.70F, 0.90F, 6, 6),
   PREMIUM("premium", 2600, 2800, 55000, 60000, 72, 76, 0.65F, 0.85F, 7, 8),
   ELITE("elite", 2800, 3000, 60000, 70000, 72, 81, 0.60F, 0.80F, 9, 8);

   private final String key;
   private final int fomMin;
   private final int fomMax;
   private final int gainMin;
   private final int gainMax;
   private final int resolutionMin;
   private final int resolutionMax;
   private final float haloMin;
   private final float haloMax;
   private final int cost;
   private final int goldCost;

   TubeGrade(String key, int fomMin, int fomMax, int gainMin, int gainMax, int resolutionMin, int resolutionMax, float haloMin, float haloMax, int cost, int goldCost) {
      this.key = key;
      this.fomMin = fomMin;
      this.fomMax = fomMax;
      this.gainMin = gainMin;
      this.gainMax = gainMax;
      this.resolutionMin = resolutionMin;
      this.resolutionMax = resolutionMax;
      this.haloMin = haloMin;
      this.haloMax = haloMax;
      this.cost = cost;
      this.goldCost = goldCost;
   }

   public String translationKey() {
      return "tube_grade.realisticnightvision." + this.key;
   }

   public int fomMin() {
      return this.fomMin;
   }

   public int fomMax() {
      return this.fomMax;
   }

   public int gainMin() {
      return this.gainMin;
   }

   public int gainMax() {
      return this.gainMax;
   }

   public int resolutionMin() {
      return this.resolutionMin;
   }

   public int resolutionMax() {
      return this.resolutionMax;
   }

   public float haloMin() {
      return this.haloMin;
   }

   public float haloMax() {
      return this.haloMax;
   }

   /** Gold ingots the calibration costs (with the diamonds: every grade costs something different). */
   public int goldCost() {
      return this.goldCost;
   }

   /**
    * Whether tubes of this phosphor are made in this grade: white phosphor came with later production, so there are no
    * white Gen 2 or early (OMNI III/IV era) Gen 3 tubes.
    */
   public boolean availableFor(NightVisionGoggleType.Phosphor phosphor) {
      return phosphor != NightVisionGoggleType.Phosphor.WHITE || this != GEN_2 && this != OMNI_III;
   }

   /** Diamonds the calibration costs. */
   public int cost() {
      return this.cost;
   }

   public static TubeGrade byIndex(int index) {
      TubeGrade[] grades = values();
      return grades[Mth.clamp(index, 0, grades.length - 1)];
   }

   /**
    * Calibrates a tube to this grade. The FOM lands somewhere in the grade's range (more often in its lower half, as
    * with real production batches); resolution and SNR make it up between them; a better tube within its grade tends
    * to have a smaller halo; gain varies on its own.
    */
   public TubeSpecs roll(RandomSource random) {
      // Triangular distribution, peaking at 40 % of the range.
      float u = random.nextFloat();
      float mode = 0.4F;
      float t = u < mode ? (float)Math.sqrt(u * mode) : 1.0F - (float)Math.sqrt((1.0F - u) * (1.0F - mode));
      int targetFom = Math.round(this.fomMin + t * (this.fomMax - this.fomMin));
      int resolution = this.resolutionMin + random.nextInt(this.resolutionMax - this.resolutionMin + 1);
      float snr = Math.round(targetFom / (float)resolution * 10.0F) / 10.0F;
      int fom = Mth.clamp(Math.round(resolution * snr), this.fomMin, this.fomMax);
      int gain = Math.round(Mth.lerp(random.nextFloat(), this.gainMin, this.gainMax) / 100.0F) * 100;
      float quality = (fom - this.fomMin) / (float)Math.max(1, this.fomMax - this.fomMin);
      float halo = Mth.clamp(Mth.lerp(1.0F - quality, this.haloMin, this.haloMax) + (random.nextFloat() - 0.5F) * 0.1F, this.haloMin, this.haloMax);
      halo = Math.round(halo * 100.0F) / 100.0F;
      return new TubeSpecs(fom, resolution, snr, gain, halo, this.ordinal());
   }
}
