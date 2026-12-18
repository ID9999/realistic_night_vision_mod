package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/**
 * Optional Curios integration: with Curios installed, goggles are worn in their own Curios slot ("nvg", defined in
 * {@code data/realisticnightvision/curios}), which - unlike the mod's own inventory slot - also shows in creative.
 *
 * Only {@link #isLoaded()} may be called without Curios; everything else is reached only after checking it, so the
 * Curios classes are never loaded when Curios is absent.
 */
public final class CuriosCompat {
   public static final String SLOT = "nvg";
   private static final boolean LOADED = ModList.get().isLoaded("curios");

   private CuriosCompat() {
   }

   public static boolean isLoaded() {
      return LOADED;
   }

   /** The goggles in the entity's Curios goggle slot, or empty. */
   public static ItemStack worn(LivingEntity player) {
      return Impl.worn(player);
   }

   /** Puts {@code stack} into the Curios goggle slot and returns what was there before. */
   public static ItemStack swap(Player player, ItemStack stack) {
      return Impl.swap(player, stack);
   }

   /** Whether the player has a Curios goggle slot (false while Curios is still setting the player up). */
   public static boolean hasSlot(Player player) {
      return Impl.hasSlot(player);
   }

   /** Kept apart so the Curios API classes are only loaded once Curios is known to be present. */
   private static final class Impl {
      static ItemStack worn(LivingEntity player) {
         return CuriosApi.getCuriosInventory(player)
            .resolve().flatMap(inventory -> inventory.getStacksHandler(SLOT))
            .filter(handler -> handler.getSlots() > 0)
            .map(handler -> handler.getStacks().getStackInSlot(0))
            .orElse(ItemStack.EMPTY);
      }

      static boolean hasSlot(Player player) {
         return CuriosApi.getCuriosInventory(player).resolve().flatMap(inventory -> inventory.getStacksHandler(SLOT)).filter(handler -> handler.getSlots() > 0).isPresent();
      }

      static ItemStack swap(Player player, ItemStack stack) {
         ICurioStacksHandler handler = CuriosApi.getCuriosInventory(player).resolve().flatMap(inventory -> inventory.getStacksHandler(SLOT)).orElse(null);
         if (handler == null || handler.getSlots() == 0) {
            return stack;
         }
         ItemStack previous = handler.getStacks().getStackInSlot(0);
         handler.getStacks().setStackInSlot(0, stack);
         return previous;
      }
   }
}
