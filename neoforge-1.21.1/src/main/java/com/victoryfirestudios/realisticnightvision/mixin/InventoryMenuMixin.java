package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.NightVisionGoggleMenuSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlotOwner;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({InventoryMenu.class})
public abstract class InventoryMenuMixin extends RecipeBookMenu<CraftingInput, CraftingRecipe> {
   protected InventoryMenuMixin(MenuType<?> menuType, int containerId) {
      super(menuType, containerId);
   }

   @Inject(
      method = {"<init>"},
      at = {@At("RETURN")},
      require = 1
   )
   private void realisticnightvision$addGoggleSlot(Inventory inventory, boolean active, Player owner, CallbackInfo callback) {
      // With Curios installed, goggles are worn in the Curios goggle slot instead (also visible in creative).
      if (owner instanceof NightVisionGoggleSlotOwner slotOwner && !com.victoryfirestudios.realisticnightvision.CuriosCompat.isLoaded()) {
         this.addSlot(new NightVisionGoggleMenuSlot(slotOwner.realisticnightvision$getGoggleSlotContainer(), owner, 77, 44));
      }
   }

   @Inject(
      method = {"quickMoveStack"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false,
      require = 1
   )
   private void realisticnightvision$quickMoveGoggles(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> callback) {
      InventoryMenu menu = (InventoryMenu)(Object)this;
      if (slotIndex >= 0 && slotIndex < menu.slots.size()) {
         int goggleSlotIndex = -1;

         for (int index = 0; index < menu.slots.size(); index++) {
            if (menu.slots.get(index) instanceof NightVisionGoggleMenuSlot) {
               goggleSlotIndex = index;
               break;
            }
         }

         if (goggleSlotIndex >= 0) {
            Slot slot = (Slot)menu.slots.get(slotIndex);
            if (slot.hasItem()) {
               ItemStack moving = slot.getItem();
               ItemStack original = moving.copy();
               if (slotIndex == goggleSlotIndex) {
                  if (!this.moveItemStackTo(moving, 9, 45, true)) {
                     callback.setReturnValue(ItemStack.EMPTY);
                     return;
                  }
               } else {
                  if (!NightVisionGoggleSlot.isValidStack(moving) || ((Slot)menu.slots.get(goggleSlotIndex)).hasItem()) {
                     return;
                  }

                  if (!this.moveItemStackTo(moving, goggleSlotIndex, goggleSlotIndex + 1, false)) {
                     callback.setReturnValue(ItemStack.EMPTY);
                     return;
                  }
               }

               if (moving.isEmpty()) {
                  slot.setByPlayer(ItemStack.EMPTY, original);
               } else {
                  slot.setChanged();
               }

               if (moving.getCount() == original.getCount()) {
                  callback.setReturnValue(ItemStack.EMPTY);
               } else {
                  slot.onTake(player, moving);
                  callback.setReturnValue(original);
               }
            }
         }
      }
   }
}
