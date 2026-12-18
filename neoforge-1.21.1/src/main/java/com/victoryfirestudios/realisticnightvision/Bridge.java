package com.victoryfirestudios.realisticnightvision;

import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The dual bridge mount: worn in the goggle slot, it carries two devices on articulating arms, one per eye. Each side
 * takes a PVS-14 monocular (with its own tube and optionally a clip-on thermal) or a Skeet IR thermal monocular. The
 * devices are real item stacks stored in the bridge (taking one out gives back exactly that device).
 *
 * <p>Side 0 is the wearer's left (on the left of the view), side 1 the right, like the other goggles' slots.
 */
public final class Bridge {
   public static final int SIDES = 2;
   private static final String BLACK_HOT = "RnvThermalBlackHot";

   private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, RealisticNightVision.MODID);
   public static final Supplier<DataComponentType<ItemContainerContents>> DEVICES = COMPONENTS.register(
      "bridge_devices",
      () -> DataComponentType.<ItemContainerContents>builder()
         .persistent(ItemContainerContents.CODEC)
         .networkSynchronized(ItemContainerContents.STREAM_CODEC)
         .cacheEncoding()
         .build()
   );

   private Bridge() {
   }

   public static void register(IEventBus modEventBus) {
      COMPONENTS.register(modEventBus);
   }

   public static boolean isBridge(ItemStack stack) {
      return NightVisionGoggleType.fromStack(stack) == NightVisionGoggleType.NVG_BRIDGE;
   }

   /** A night vision monocular that fits on the bridge (PVS-14). */
   public static boolean isNightVision(ItemStack stack) {
      return NightVisionGoggleType.fromStack(stack) == NightVisionGoggleType.PVS_14_MONOCULAR;
   }

   /** A thermal monocular (Skeet IR): it only works on the bridge. */
   public static boolean isThermal(ItemStack stack) {
      return stack.getItem() instanceof SkeetIrItem;
   }

   public static boolean isDevice(ItemStack stack) {
      return isNightVision(stack) || isThermal(stack);
   }

   /** Both sides' devices (empty where none is mounted). */
   public static NonNullList<ItemStack> devices(ItemStack bridge) {
      NonNullList<ItemStack> items = NonNullList.withSize(SIDES, ItemStack.EMPTY);
      ItemContainerContents contents = bridge.isEmpty() ? null : bridge.get(DEVICES.get());
      if (contents != null) {
         contents.copyInto(items);
      }
      return items;
   }

   public static ItemStack device(ItemStack bridge, int side) {
      return side < 0 || side >= SIDES || !isBridge(bridge) ? ItemStack.EMPTY : devices(bridge).get(side);
   }

   public static void setDevices(ItemStack bridge, NonNullList<ItemStack> devices) {
      boolean any = false;
      NonNullList<ItemStack> items = NonNullList.withSize(SIDES, ItemStack.EMPTY);
      for (int i = 0; i < Math.min(SIDES, devices.size()); i++) {
         ItemStack device = devices.get(i);
         if (isDevice(device)) {
            items.set(i, device.copyWithCount(1));
            any = true;
         }
      }
      if (any) {
         bridge.set(DEVICES.get(), ItemContainerContents.fromItems(items));
      } else {
         bridge.remove(DEVICES.get());
      }
   }

   /** Replaces one side's device (a changed copy of it). */
   public static void setDevice(ItemStack bridge, int side, ItemStack device) {
      NonNullList<ItemStack> devices = devices(bridge);
      devices.set(side, device);
      setDevices(bridge, devices);
   }

   /** How many devices are mounted (decides between the monocular and the binocular view). */
   public static int count(ItemStack bridge) {
      int count = 0;
      for (ItemStack device : devices(bridge)) {
         count += isDevice(device) ? 1 : 0;
      }
      return count;
   }

   /**
    * Whether the view is a monocular's. Two of a kind (two night vision monoculars, or two thermals) give the wider
    * binocular view; one device, or a night vision with a thermal, show the monocular's circle (the thermal image
    * blended into the night vision one).
    */
   public static boolean monocularView(ItemStack bridge) {
      int nightVision = 0;
      int thermal = 0;
      for (ItemStack device : devices(bridge)) {
         nightVision += isNightVision(device) ? 1 : 0;
         thermal += isThermal(device) ? 1 : 0;
      }
      return nightVision < 2 && thermal < 2;
   }

   /** Where a side's circle sits in the view's mask (x, texture pixels) and its radius. */
   public static float circleX(ItemStack bridge, int side) {
      return monocularView(bridge) ? 164.5F : (side == 0 ? 161.5F : 167.5F);
   }

   public static float circleRadius(ItemStack bridge) {
      return monocularView(bridge) ? 19.5F : 20.5F;
   }

   /** Thermal polarity: black hot (hot things dark) instead of white hot. Kept on the thermal device itself. */
   public static boolean blackHot(ItemStack thermal) {
      CustomData data = thermal.get(DataComponents.CUSTOM_DATA);
      return data != null && data.copyTag().getBoolean(BLACK_HOT);
   }

   public static void setBlackHot(ItemStack thermal, boolean blackHot) {
      CustomData.update(DataComponents.CUSTOM_DATA, thermal, tag -> tag.putBoolean(BLACK_HOT, blackHot));
   }
}
