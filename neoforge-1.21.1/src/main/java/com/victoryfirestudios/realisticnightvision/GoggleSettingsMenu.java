package com.victoryfirestudios.realisticnightvision;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The goggle settings: one slot for a clip-on imager (stored inside the worn goggles) plus the player inventory.
 * The position sliders and the head preview are client-side only (see GoggleSettingsScreen).
 */
public final class GoggleSettingsMenu extends AbstractContainerMenu {
   private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RealisticNightVision.MODID);
   public static final Supplier<MenuType<GoggleSettingsMenu>> TYPE = MENUS.register(
      "goggle_settings", () -> IMenuTypeExtension.create((id, inventory, buffer) -> new GoggleSettingsMenu(id, inventory))
   );

   /** Layout (shared with the screen): clip-on slots in a row, left to right (one per optic pod). */
   public static final int CLIP_ON_X = 137;
   public static final int CLIP_ON_Y = 124;
   public static final int CLIP_ON_SPACING = 32;
   public static final int INVENTORY_X = 84;
   public static final int INVENTORY_Y = 152;
   /** Bridge mount: its two device slots (left, right), right of the clip-on slots. */
   public static final int DEVICE_X = 217;
   public static final int DEVICE_SPACING = 48;
   /** Menu slot indices: clip-ons, then the bridge's devices, then the player inventory. */
   public static final int DEVICE_SLOT = ClipOn.MAX_SLOTS;
   public static final int INVENTORY_SLOT = DEVICE_SLOT + Bridge.SIDES;

   private final Player player;
   private boolean loading;
   private final SimpleContainer clipOn = new SimpleContainer(ClipOn.MAX_SLOTS) {
      @Override
      public boolean canPlaceItem(int slot, ItemStack stack) {
         return ClipOn.isClipOn(stack);
      }

      @Override
      public int getMaxStackSize() {
         return 1;
      }

      @Override
      public void setChanged() {
         super.setChanged();
         if (GoggleSettingsMenu.this.loading) {
            return;
         }
         // Write straight into the worn goggles.
         ItemStack goggles = NightVisionGoggleSlot.wornStack(GoggleSettingsMenu.this.player);
         if (NightVisionGoggleSlot.isValidStack(goggles)) {
            net.minecraft.core.NonNullList<ItemStack> items = net.minecraft.core.NonNullList.withSize(ClipOn.MAX_SLOTS, ItemStack.EMPTY);
            for (int i = 0; i < ClipOn.MAX_SLOTS; i++) {
               items.set(i, this.getItem(i));
            }
            ClipOn.fitAll(goggles, items);
            // On the bridge the clip-ons live inside the mounted monoculars: show the monoculars as they are now,
            // or taking one out would hand back its old copy (with the clip-on still on it).
            if (Bridge.isBridge(goggles)) {
               GoggleSettingsMenu.this.loadDevices(goggles);
            }
         }
      }
   };

   /** The bridge mount's two devices (stored inside the worn bridge). */
   private final SimpleContainer devices = new SimpleContainer(Bridge.SIDES) {
      @Override
      public boolean canPlaceItem(int slot, ItemStack stack) {
         return Bridge.isDevice(stack);
      }

      @Override
      public int getMaxStackSize() {
         return 1;
      }

      @Override
      public void setChanged() {
         super.setChanged();
         if (GoggleSettingsMenu.this.loading) {
            return;
         }
         ItemStack bridge = NightVisionGoggleSlot.wornStack(GoggleSettingsMenu.this.player);
         if (Bridge.isBridge(bridge)) {
            net.minecraft.core.NonNullList<ItemStack> items = net.minecraft.core.NonNullList.withSize(Bridge.SIDES, ItemStack.EMPTY);
            for (int i = 0; i < Bridge.SIDES; i++) {
               items.set(i, this.getItem(i));
            }
            Bridge.setDevices(bridge, items);
            // Each clip-on belongs to its side's monocular: show what the devices now carry.
            GoggleSettingsMenu.this.loadClipOns(bridge);
         }
      }
   };

   private void loadDevices(ItemStack goggles) {
      net.minecraft.core.NonNullList<ItemStack> mounted = Bridge.devices(goggles);
      boolean bridge = Bridge.isBridge(goggles);
      this.loading = true;
      for (int i = 0; i < Bridge.SIDES; i++) {
         this.devices.setItem(i, bridge ? mounted.get(i) : ItemStack.EMPTY);
      }
      this.loading = false;
   }

   /**
    * The slots only show what the worn goggles hold. If the goggles were changed some other way (a clip-on setting,
    * a thermal's polarity, the goggles themselves swapped), show them again before anything can be taken out.
    */
   private void syncWithWorn() {
      ItemStack goggles = NightVisionGoggleSlot.wornStack(this.player);
      net.minecraft.core.NonNullList<ItemStack> mounted = Bridge.devices(goggles);
      boolean bridge = Bridge.isBridge(goggles);
      for (int i = 0; i < Bridge.SIDES; i++) {
         if (!ItemStack.matches(this.devices.getItem(i), bridge ? mounted.get(i) : ItemStack.EMPTY)) {
            this.loadDevices(goggles);
            break;
         }
      }
      net.minecraft.core.NonNullList<ItemStack> fitted = ClipOn.fittedAll(goggles);
      for (int i = 0; i < ClipOn.MAX_SLOTS; i++) {
         if (!ItemStack.matches(this.clipOn.getItem(i), fitted.get(i))) {
            this.loadClipOns(goggles);
            break;
         }
      }
   }

   @Override
   public void broadcastChanges() {
      if (!this.player.level().isClientSide) {
         this.syncWithWorn();
      }
      super.broadcastChanges();
   }

   private void loadClipOns(ItemStack goggles) {
      net.minecraft.core.NonNullList<ItemStack> fitted = ClipOn.fittedAll(goggles);
      this.loading = true;
      for (int i = 0; i < ClipOn.MAX_SLOTS; i++) {
         this.clipOn.setItem(i, fitted.get(i));
      }
      this.loading = false;
   }

   public GoggleSettingsMenu(int id, Inventory inventory) {
      super(TYPE.get(), id);
      this.player = inventory.player;
      ItemStack goggles = NightVisionGoggleSlot.wornStack(this.player);
      this.loadClipOns(goggles);
      this.loadDevices(goggles);

      for (int i = 0; i < ClipOn.MAX_SLOTS; i++) {
         int index = i;
         this.addSlot(new Slot(this.clipOn, i, CLIP_ON_X + i * CLIP_ON_SPACING, CLIP_ON_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
               return ClipOn.isClipOn(stack) && this.isActive() && ClipOn.canFit(NightVisionGoggleSlot.wornStack(GoggleSettingsMenu.this.player), index);
            }

            @Override
            public int getMaxStackSize() {
               return 1;
            }

            /** Only as many slots as the worn goggles have optic pods. */
            @Override
            public boolean isActive() {
               ItemStack worn = NightVisionGoggleSlot.wornStack(GoggleSettingsMenu.this.player);
               // On the bridge: only for a side with a night vision monocular mounted.
               boolean available = Bridge.isBridge(worn) ? ClipOn.canFit(worn, index) : index < ClipOn.slots(worn);
               return available || this.hasItem();
            }
         });
      }
      for (int i = 0; i < Bridge.SIDES; i++) {
         this.addSlot(new Slot(this.devices, i, DEVICE_X + i * DEVICE_SPACING, CLIP_ON_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
               return Bridge.isDevice(stack) && this.isActive();
            }

            @Override
            public int getMaxStackSize() {
               return 1;
            }

            /** Only with the bridge mount worn. */
            @Override
            public boolean isActive() {
               return Bridge.isBridge(NightVisionGoggleSlot.wornStack(GoggleSettingsMenu.this.player)) || this.hasItem();
            }
         });
      }
      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(inventory, column + row * 9 + 9, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
         }
      }
      for (int column = 0; column < 9; column++) {
         this.addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, INVENTORY_Y + 58));
      }
   }

   public static void register(IEventBus modEventBus) {
      MENUS.register(modEventBus);
   }

   /** Server: opens the goggle settings for this player. */
   public static void open(Player player) {
      player.openMenu(new SimpleMenuProvider(
         (id, inventory, ignored) -> new GoggleSettingsMenu(id, inventory),
         Component.translatable("screen.realisticnightvision.goggle_settings")
      ));
   }

   @Override
   public ItemStack quickMoveStack(Player player, int index) {
      Slot slot = this.slots.get(index);
      if (!slot.hasItem()) {
         return ItemStack.EMPTY;
      }
      ItemStack moving = slot.getItem();
      ItemStack original = moving.copy();
      if (index < INVENTORY_SLOT) {
         if (!this.moveItemStackTo(moving, INVENTORY_SLOT, this.slots.size(), true)) {
            return ItemStack.EMPTY;
         }
      } else {
         // Into the first free clip-on slot, or a device into the bridge.
         boolean moved = false;
         for (int i = 0; i < INVENTORY_SLOT && !moved; i++) {
            Slot target = this.slots.get(i);
            if (target.mayPlace(moving) && !target.hasItem()) {
               moved = this.moveItemStackTo(moving, i, i + 1, false);
            }
         }
         if (!moved) {
            return ItemStack.EMPTY;
         }
      }
      if (moving.isEmpty()) {
         slot.setByPlayer(ItemStack.EMPTY);
      } else {
         slot.setChanged();
      }
      return original;
   }

   @Override
   public boolean stillValid(Player player) {
      return player.isAlive();
   }
}
