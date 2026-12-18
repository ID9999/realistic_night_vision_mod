package com.victoryfirestudios.realisticnightvision.port;

import net.minecraft.world.item.Item;

public class HeldModelItem extends Item {
   public HeldModelItem(Item.Properties properties) {
      super(properties);
   }

   @Override
   public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
      consumer.accept(com.victoryfirestudios.realisticnightvision.port.HeldModel.extensions());
   }

}
