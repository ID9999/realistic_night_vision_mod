package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.client.ThermalLens;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional Point Blank integration: notes which Iris colour buffer Point Blank picked for its scope view (see
 * {@link ThermalLens}), so the environmental darkness can leave the thermal display alone. Only observes the result;
 * does nothing when Point Blank or Iris isn't installed.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.compat.iris.IrisShaderUtil")
public abstract class PointBlankPipLayerMixin {
   @Inject(method = "findAvailableRenderTarget", at = @At("RETURN"), require = 0, remap = false)
   private static void realisticnightvision$noteScopeBuffer(CallbackInfoReturnable<Integer> callback) {
      ThermalLens.noteAuxIndex(callback.getReturnValue());
   }
}
