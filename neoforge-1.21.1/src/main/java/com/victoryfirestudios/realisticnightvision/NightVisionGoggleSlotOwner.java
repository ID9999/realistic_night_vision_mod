package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

public interface NightVisionGoggleSlotOwner {
   Container realisticnightvision$getGoggleSlotContainer();

   ItemStack realisticnightvision$getGoggleSlotItem();

   void realisticnightvision$setGoggleSlotItem(ItemStack var1);
}
