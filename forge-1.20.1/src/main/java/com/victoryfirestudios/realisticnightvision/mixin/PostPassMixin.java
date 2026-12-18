package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.RealisticNightVisionClient;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PostPass.class})
public class PostPassMixin {
   @Inject(
      method = {"process(F)V"},
      at = {@At("HEAD")},
      require = 1
   )
   private void realisticnightvision$preparePass(float time, CallbackInfo callback) {
      RealisticNightVisionClient.preparePostPass(((PostPass)(Object)this).getEffect());
   }

   @Inject(method = {"process(F)V"}, at = {@At("RETURN")}, require = 1)
   private void realisticnightvision$restoreBlend(float time, CallbackInfo callback) {
      if (((PostPass)(Object)this).getEffect().getName().startsWith("realisticnightvision:")) {
         new com.mojang.blaze3d.shaders.BlendMode(770, 771, 32774).apply();
      }
   }
}
