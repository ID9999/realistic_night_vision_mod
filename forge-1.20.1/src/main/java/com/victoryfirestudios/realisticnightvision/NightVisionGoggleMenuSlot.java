package com.victoryfirestudios.realisticnightvision;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class NightVisionGoggleMenuSlot extends Slot {
   private final Player owner;

   public NightVisionGoggleMenuSlot(Container container, Player owner, int x, int y) {
      super(container, 0, x, y);
      this.owner = owner;
   }

   public boolean mayPlace(ItemStack stack) {
      return NightVisionGoggleSlot.isValidStack(stack);
   }

   public int getMaxStackSize() {
      return 1;
   }

   public int getMaxStackSize(ItemStack stack) {
      return 1;
   }

   public boolean mayPickup(Player player) {
      return true;
   }

   public boolean isActive() {
      return !this.owner.isCreative();
   }

   public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
      return Pair.of(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_HELMET);
   }
}
