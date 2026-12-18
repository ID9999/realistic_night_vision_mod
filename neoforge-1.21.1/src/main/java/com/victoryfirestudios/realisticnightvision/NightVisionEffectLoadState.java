package com.victoryfirestudios.realisticnightvision;

import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

final class NightVisionEffectLoadState {
   @Nullable
   private ResourceLocation failedEffect;

   boolean shouldAttemptLoad(ResourceLocation effect) {
      return !effect.equals(this.failedEffect);
   }

   void recordFailure(ResourceLocation effect) {
      this.failedEffect = effect;
   }

   void recordSuccess(ResourceLocation effect) {
      if (effect.equals(this.failedEffect)) {
         this.failedEffect = null;
      }
   }

   void resetFailure() {
      this.failedEffect = null;
   }
}
