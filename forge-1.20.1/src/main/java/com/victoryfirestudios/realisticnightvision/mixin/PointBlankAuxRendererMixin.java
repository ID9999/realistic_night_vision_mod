package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.client.ThermalScope;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional Point Blank integration: lets thermal scopes turn the magnified scope view into a thermal image right
 * after Point Blank has rendered it (see {@link ThermalScope}). Does nothing when Point Blank isn't installed.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.client.render.AuxLevelRenderer")
public abstract class PointBlankAuxRendererMixin {
   @Shadow(remap = false)
   private RenderTarget renderTarget;

   @Inject(method = "renderToTarget", at = @At("HEAD"), require = 0, remap = false)
   private void realisticnightvision$beginScopeView(CallbackInfo callback) {
      ThermalScope.beginAuxPass();
   }

   @Inject(method = "renderToTarget", at = @At("RETURN"), require = 0, remap = false)
   private void realisticnightvision$endScopeView(CallbackInfo callback) {
      ThermalScope.endAuxPass(this.renderTarget);
   }
}
