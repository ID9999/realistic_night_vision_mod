package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

public final class NightVisionGoggleSlotContainer extends SimpleContainer {
   public NightVisionGoggleSlotContainer() {
      super(1);
   }

   public boolean canPlaceItem(int slot, ItemStack stack) {
      return NightVisionGoggleSlot.isValidStack(stack);
   }

   public int getMaxStackSize() {
      return 1;
   }
}
