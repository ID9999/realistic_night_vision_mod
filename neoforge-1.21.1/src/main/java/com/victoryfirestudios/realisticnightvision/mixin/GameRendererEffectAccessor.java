package com.victoryfirestudios.realisticnightvision.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({GameRenderer.class})
public interface GameRendererEffectAccessor {
   @Accessor(
      value = "effectActive",
      remap = false
   )
   boolean realisticnightvision$isEffectActive();
}
