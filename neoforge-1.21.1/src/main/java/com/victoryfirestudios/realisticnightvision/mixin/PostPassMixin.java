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
      remap = false,
      require = 1
   )
   private void realisticnightvision$preparePass(float time, CallbackInfo callback) {
      RealisticNightVisionClient.preparePostPass(((PostPass)(Object)this).getEffect());
   }
}
