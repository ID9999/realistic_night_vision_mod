package com.victoryfirestudios.realisticnightvision.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({GameRenderer.class})
public interface GameRendererInvoker {
   @Invoker(
      value = "loadEffect",
      remap = false
   )
   void realisticnightvision$loadEffect(ResourceLocation var1);
}
