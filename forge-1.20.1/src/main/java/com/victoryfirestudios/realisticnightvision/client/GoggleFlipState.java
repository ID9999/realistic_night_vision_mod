package com.victoryfirestudios.realisticnightvision.client;

import net.minecraft.util.Mth;

final class GoggleFlipState {
   private Object equipment;
   private boolean deployed;
   private float start;
   private long startMillis;

   void clear() {
      this.equipment = null;
   }

   void update(Object equipment, boolean deployed, boolean animate, long now, GoggleFlipMotion motion) {
      if (equipment != null && this.equipment == equipment && animate) {
         if (this.deployed == deployed) {
            return;
         }

         this.start = this.position(now, motion);
      } else {
         this.start = deployed ? 1.0F : 0.0F;
      }

      this.equipment = equipment;
      this.deployed = deployed;
      this.startMillis = now;
   }

   float position(long now, GoggleFlipMotion motion) {
      float elapsed = (float)Math.max(0L, now - this.startMillis);
      return this.deployed
         ? Mth.clamp(this.start + elapsed / motion.down().durationMillis(), 0.0F, 1.0F)
         : Mth.clamp(this.start - elapsed / motion.up().durationMillis(), 0.0F, 1.0F);
   }
}
