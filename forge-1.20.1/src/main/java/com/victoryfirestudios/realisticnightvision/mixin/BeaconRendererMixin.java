package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.client.ThermalSurface;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** While a thermal imager is in use, a beacon's beam leaves no depth behind: it is light, not a thing. */
@Mixin(BeaconRenderer.class)
public abstract class BeaconRendererMixin {
   @ModifyArg(
      method = "renderBeaconBeam(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/resources/ResourceLocation;FFJII[FFF)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;beaconBeam(Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/client/renderer/RenderType;"),
      index = 1,
      require = 0
   )
   private static boolean realisticnightvision$noBeamDepth(boolean translucent) {
      return translucent || ThermalSurface.active();
   }
}
