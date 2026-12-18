package com.victoryfirestudios.realisticnightvision;

import javax.annotation.Nullable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class NightVisionGoggleSlot {
   public static final int PLAYER_INVENTORY_START = 9;
   public static final int PLAYER_HOTBAR_END = 45;
   public static final int GUI_X = 77;
   public static final int GUI_Y = 44;

   private NightVisionGoggleSlot() {
   }

   public static boolean isValidStack(ItemStack stack) {
      return NightVisionGoggleType.fromStack(stack) != null;
   }

   /**
    * The goggles in the dedicated goggle slot: the mod's own slot (players only), or the Curios slot when Curios is
    * installed (any entity Curios gives an "nvg" slot, e.g. Custom NPCs).
    */
   public static ItemStack slotStack(LivingEntity player) {
      if (player instanceof NightVisionGoggleSlotOwner owner) {
         ItemStack custom = owner.realisticnightvision$getGoggleSlotItem();
         if (isValidStack(custom)) {
            return custom;
         }
      }
      if (CuriosCompat.isLoaded()) {
         ItemStack curio = CuriosCompat.worn(player);
         if (isValidStack(curio)) {
            return curio;
         }
      }
      return ItemStack.EMPTY;
   }

   public static ItemStack wornStack(LivingEntity player) {
      ItemStack slot = slotStack(player);
      if (!slot.isEmpty()) {
         return slot;
      }

      ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
      return isValidStack(helmet) ? helmet : ItemStack.EMPTY;
   }

   public static ItemStack normalizedStack(ItemStack stack) {
      return isValidStack(stack) ? stack.copyWithCount(1) : ItemStack.EMPTY;
   }

   public static ItemStack stackForClone(ItemStack original, boolean wasDeath, boolean keepInventory) {
      if (original.isEmpty()) {
         return ItemStack.EMPTY;
      } else {
         return wasDeath && !keepInventory ? ItemStack.EMPTY : normalizedStack(original);
      }
   }

   @Nullable
   public static NightVisionGoggleType findActiveGoggle(ItemStack customSlot, ItemStack helmet, ItemStack mainHand, ItemStack offhand) {
      return findActiveGoggle(customSlot, helmet, mainHand, offhand, true);
   }

   @Nullable
   public static NightVisionGoggleType findActiveGoggle(
      ItemStack customSlot, ItemStack helmet, ItemStack mainHand, ItemStack offhand, boolean allowHandFallback
   ) {
      NightVisionGoggleType customGoggles = NightVisionGoggleType.fromStack(customSlot);
      if (customGoggles != null) {
         return customGoggles;
      } else {
         NightVisionGoggleType helmetGoggles = NightVisionGoggleType.fromStack(helmet);
         if (helmetGoggles != null) {
            return helmetGoggles;
         } else if (!allowHandFallback) {
            return null;
         } else {
            NightVisionGoggleType mainHandGoggles = NightVisionGoggleType.fromStack(mainHand);
            return mainHandGoggles != null ? mainHandGoggles : NightVisionGoggleType.fromStack(offhand);
         }
      }
   }
}
