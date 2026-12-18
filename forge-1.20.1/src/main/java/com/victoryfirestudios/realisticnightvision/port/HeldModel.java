package com.victoryfirestudios.realisticnightvision.port;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Client: items drawn as their 3D model in the hand. */
public final class HeldModel {
   private HeldModel() {
   }

   public static IClientItemExtensions extensions() {
      return new IClientItemExtensions() {
         private BlockEntityWithoutLevelRenderer renderer;

         @Override
         public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (this.renderer == null) {
               this.renderer = new com.victoryfirestudios.realisticnightvision.client.GoggleItemRenderer();
            }
            return this.renderer;
         }
      };
   }
}
