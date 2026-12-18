package com.victoryfirestudios.realisticnightvision.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({GameRenderer.class})
public class GameRendererMixin {
   @Inject(
      at = {@At("HEAD")},
      method = {"getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"},
      cancellable = true,
      remap = false,
      require = 1
   )
   private static void getNightVisionScale(LivingEntity living, float num, CallbackInfoReturnable<Float> callback) {
      callback.setReturnValue(0.0F);
   }

   /**
    * F4 switches the current full-screen effect off (vanilla's spectator view toggle). The darkness, night vision and
    * flashlight are such effects, so F4 would remove them: it is ignored while one of this mod's effects is running.
    */
   @Inject(at = @At("HEAD"), method = "togglePostEffect()V", cancellable = true, remap = false, require = 0)
   private void realisticnightvision$keepOwnEffect(org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {
      net.minecraft.client.renderer.PostChain effect = ((GameRenderer)(Object)this).currentEffect();
      if (effect != null && effect.getName().startsWith("realisticnightvision:")) {
         callback.cancel();
      }
   }
}
