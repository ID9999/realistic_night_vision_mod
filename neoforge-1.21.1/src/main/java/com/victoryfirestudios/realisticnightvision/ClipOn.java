package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Clip-on imagers (PAS-29B ECOTI) fitted to night vision goggles: one per optic pod (mono/bino/biocular 1, RPNVG 2,
 * panoramic 4). The fitted clip-ons, their placement and mode are stored inside the goggles item, so they stay with
 * them, are saved with them and are seen by other players.
 */
public final class ClipOn {
   /** Most clip-ons any goggles take (panoramic). */
   public static final int MAX_SLOTS = 4;
   /** Largest placement offset in each direction (pixels) and rotation (degrees). */
   public static final float RANGE = 4.0F;
   public static final float ROTATION_RANGE = 180.0F;
   public static final int MODE_OUTLINE = 0;
   public static final int MODE_HIGHLIGHT = 1;
   /** up, side, forward (pixels), rotation, tilt (degrees). */
   public static final int PLACEMENT_VALUES = 5;
   private static final String[] KEYS = {"RnvClipUp", "RnvClipSide", "RnvClipForward", "RnvClipRotation", "RnvClipTilt"};
   private static final String MODE = "RnvClipMode";

   private ClipOn() {
   }

   public static boolean isClipOn(ItemStack stack) {
      return stack.is(RealisticNightVisionItems.PAS29B_ECOTI.get());
   }

   /** How many clip-ons these goggles take. */
   public static int slots(ItemStack goggles) {
      NightVisionGoggleType type = NightVisionGoggleType.fromStack(goggles);
      if (type == NightVisionGoggleType.NVG_BRIDGE) {
         // One per side: the clip-on of that side's night vision monocular.
         return Bridge.SIDES;
      }
      // Fusion goggles have their thermal imager built in: no clip-ons.
      return type == null || type.isFusion() ? 0 : type.overlayProfile().clipOnSlots();
   }

   /** Whether a clip-on can go into this slot (on the bridge: only on a night vision monocular). */
   public static boolean canFit(ItemStack goggles, int slot) {
      if (Bridge.isBridge(goggles)) {
         return slot < Bridge.SIDES && Bridge.isNightVision(Bridge.device(goggles, slot));
      }
      return slot < slots(goggles);
   }

   /** All slots' clip-ons (empty where none is fitted). */
   public static NonNullList<ItemStack> fittedAll(ItemStack goggles) {
      NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
      if (Bridge.isBridge(goggles)) {
         for (int side = 0; side < Bridge.SIDES; side++) {
            ItemStack device = Bridge.device(goggles, side);
            if (Bridge.isNightVision(device)) {
               items.set(side, fittedAll(device).get(0));
            }
         }
         return items;
      }
      ItemContainerContents contents = goggles.isEmpty() ? null : goggles.get(DataComponents.CONTAINER);
      if (contents != null) {
         contents.copyInto(items);
      }
      return items;
   }

   /** The clip-on fitted in this slot, or empty. */
   public static ItemStack fitted(ItemStack goggles, int slot) {
      return slot < 0 || slot >= MAX_SLOTS ? ItemStack.EMPTY : fittedAll(goggles).get(slot);
   }

   public static boolean hasClipOn(ItemStack goggles, int slot) {
      return canFit(goggles, slot) && isClipOn(fitted(goggles, slot));
   }

   /** Whether any slot has a clip-on fitted. */
   public static boolean hasAny(ItemStack goggles) {
      for (int i = 0; i < slots(goggles); i++) {
         if (hasClipOn(goggles, i)) {
            return true;
         }
      }
      return false;
   }

   /** Stores all slots' clip-ons. */
   public static void fitAll(ItemStack goggles, NonNullList<ItemStack> clipOns) {
      if (Bridge.isBridge(goggles)) {
         // Into each side's night vision monocular (its own clip-on slot).
         NonNullList<ItemStack> devices = Bridge.devices(goggles);
         for (int side = 0; side < Bridge.SIDES; side++) {
            ItemStack device = devices.get(side);
            if (Bridge.isNightVision(device)) {
               NonNullList<ItemStack> own = fittedAll(device);
               own.set(0, side < clipOns.size() ? clipOns.get(side) : ItemStack.EMPTY);
               fitAll(device, own);
            }
         }
         Bridge.setDevices(goggles, devices);
         return;
      }
      boolean any = false;
      NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
      for (int i = 0; i < Math.min(MAX_SLOTS, clipOns.size()); i++) {
         ItemStack stack = clipOns.get(i);
         if (isClipOn(stack)) {
            items.set(i, stack.copyWithCount(1));
            any = true;
         }
      }
      if (any) {
         goggles.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
      } else {
         goggles.remove(DataComponents.CONTAINER);
      }
   }

   /** Slot 0 keeps the original keys (goggles set up before there were several slots), others get the slot number. */
   private static String key(String base, int slot) {
      return slot == 0 ? base : base + slot;
   }

   /** Where this slot's clip-on sits on the goggles: up, side, forward (pixels), rotation, tilt (degrees). */
   public static float[] placement(ItemStack goggles, int slot) {
      if (Bridge.isBridge(goggles)) {
         ItemStack device = Bridge.device(goggles, slot);
         return Bridge.isNightVision(device) ? placement(device, 0) : new float[PLACEMENT_VALUES];
      }
      float[] values = new float[PLACEMENT_VALUES];
      CustomData data = goggles.get(DataComponents.CUSTOM_DATA);
      if (data != null) {
         CompoundTag tag = data.copyTag();
         for (int i = 0; i < PLACEMENT_VALUES; i++) {
            values[i] = tag.getFloat(key(KEYS[i], slot));
         }
      }
      return values;
   }

   /** Outline (only the edges of hot things) or highlight (hot things filled in), per slot. */
   public static int mode(ItemStack goggles, int slot) {
      if (Bridge.isBridge(goggles)) {
         // A night vision monocular's clip-on mode; a thermal's polarity (highlight = black hot).
         ItemStack device = Bridge.device(goggles, slot);
         if (Bridge.isThermal(device)) {
            return Bridge.blackHot(device) ? MODE_HIGHLIGHT : MODE_OUTLINE;
         }
         return Bridge.isNightVision(device) ? mode(device, 0) : MODE_OUTLINE;
      }
      CustomData data = goggles.get(DataComponents.CUSTOM_DATA);
      return data != null && data.copyTag().getInt(key(MODE, slot)) == MODE_HIGHLIGHT ? MODE_HIGHLIGHT : MODE_OUTLINE;
   }

   /**
    * Fusion goggles: whether the thermal image's compass is shown (default on). Kept in the slot-1 mode, which fusion
    * goggles (no clip-on slots) don't use otherwise, so it is stored and synced like any clip-on setting.
    */
   public static boolean compassShown(ItemStack goggles) {
      return mode(goggles, 1) == MODE_OUTLINE;
   }

   public static void setSettings(ItemStack goggles, int slot, float[] placement, int mode) {
      if (slot < 0 || slot >= MAX_SLOTS || placement.length < PLACEMENT_VALUES) {
         return;
      }
      if (Bridge.isBridge(goggles)) {
         if (slot >= Bridge.SIDES) {
            return;
         }
         ItemStack device = Bridge.device(goggles, slot);
         if (Bridge.isThermal(device)) {
            Bridge.setBlackHot(device, mode == MODE_HIGHLIGHT);
         } else if (Bridge.isNightVision(device)) {
            setSettings(device, 0, placement, mode);
         } else {
            return;
         }
         Bridge.setDevice(goggles, slot, device);
         return;
      }
      float[] clamped = new float[PLACEMENT_VALUES];
      for (int i = 0; i < PLACEMENT_VALUES; i++) {
         float range = i >= 3 ? ROTATION_RANGE : RANGE;
         clamped[i] = Float.isFinite(placement[i]) ? Mth.clamp(placement[i], -range, range) : 0.0F;
      }
      int m = mode == MODE_HIGHLIGHT ? MODE_HIGHLIGHT : MODE_OUTLINE;
      CustomData.update(DataComponents.CUSTOM_DATA, goggles, tag -> {
         for (int i = 0; i < PLACEMENT_VALUES; i++) {
            tag.putFloat(key(KEYS[i], slot), clamped[i]);
         }
         tag.putInt(key(MODE, slot), m);
      });
   }
}
