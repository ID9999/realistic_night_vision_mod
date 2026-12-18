package com.victoryfirestudios.realisticnightvision;

import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The NVG workbench: one slot for a goggle housing and, once a housing is in, one slot per tube it takes (laid out like
 * its optics: one in the middle, a left and a right one, or four side by side). Tubes go straight into the housing, so
 * taking the housing out takes its tubes with it; the housing is given back when the menu closes.
 */
public final class NvgWorkbenchMenu extends AbstractContainerMenu {
   private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RealisticNightVision.MODID);
   public static final Supplier<MenuType<NvgWorkbenchMenu>> TYPE = MENUS.register(
      "nvg_workbench", () -> IMenuTypeExtension.create((id, inventory, buffer) -> new NvgWorkbenchMenu(id, inventory, ContainerLevelAccess.NULL))
   );

   /** Layout (shared with the screen). */
   public static final int WIDTH = 176;
   public static final int HEIGHT = 196;
   public static final int HOUSING_X = 20;
   public static final int HOUSING_Y = 30;
   public static final int TUBE_Y = 72;
   /** Tube slot x positions for housings with 1, 2 and 4 tubes (slot 0 = left on screen). */
   public static final int[][] TUBE_X = {{80}, {58, 102}, {26, 62, 98, 134}};
   public static final int INVENTORY_X = 8;
   public static final int INVENTORY_Y = 114;
   /** Menu slot indices: housing, then the tube slots of all layouts, then the player inventory. */
   public static final int HOUSING_SLOT = 0;
   public static final int FIRST_TUBE_SLOT = 1;
   public static final int TUBE_SLOT_COUNT = 7;
   public static final int FIRST_INVENTORY_SLOT = FIRST_TUBE_SLOT + TUBE_SLOT_COUNT;

   private final ContainerLevelAccess access;
   private boolean loading;
   private final SimpleContainer housing = new SimpleContainer(1) {
      @Override
      public int getMaxStackSize() {
         return 1;
      }

      @Override
      public void setChanged() {
         super.setChanged();
         NvgWorkbenchMenu.this.loadTubes();
      }
   };
   private final SimpleContainer tubes = new SimpleContainer(Tubes.MAX_SLOTS) {
      @Override
      public int getMaxStackSize() {
         return 1;
      }

      @Override
      public void setChanged() {
         super.setChanged();
         NvgWorkbenchMenu.this.storeTubes();
      }
   };

   public NvgWorkbenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
      super(TYPE.get(), id);
      this.access = access;
      this.addSlot(new Slot(this.housing, 0, HOUSING_X, HOUSING_Y) {
         @Override
         public boolean mayPlace(ItemStack stack) {
            // The bridge has no tubes of its own (its monoculars do).
            return NightVisionGoggleSlot.isValidStack(stack) && !Bridge.isBridge(stack);
         }

         @Override
         public int getMaxStackSize() {
            return 1;
         }
      });
      for (int layout = 0; layout < TUBE_X.length; layout++) {
         int tubeCount = layout == 2 ? 4 : layout + 1;
         for (int i = 0; i < TUBE_X[layout].length; i++) {
            this.addSlot(new TubeSlot(this.tubes, i, TUBE_X[layout][i], TUBE_Y, tubeCount));
         }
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

   /** The housing being worked on (empty if none). */
   public ItemStack housing() {
      return this.housing.getItem(0);
   }

   /** How many tubes the housing in the bench takes (0 without a housing). */
   public int tubeCount() {
      return Tubes.slots(this.housing());
   }

   /** A new housing: show its tubes. */
   private void loadTubes() {
      NonNullList<ItemStack> fitted = Tubes.fittedAll(this.housing());
      this.loading = true;
      for (int i = 0; i < Tubes.MAX_SLOTS; i++) {
         this.tubes.setItem(i, i < this.tubeCount() ? fitted.get(i) : ItemStack.EMPTY);
      }
      this.loading = false;
   }

   /** A tube went in or out: fit the tubes into the housing. */
   private void storeTubes() {
      ItemStack housing = this.housing();
      if (this.loading || !NightVisionGoggleSlot.isValidStack(housing)) {
         return;
      }
      NonNullList<ItemStack> items = NonNullList.withSize(Tubes.MAX_SLOTS, ItemStack.EMPTY);
      for (int i = 0; i < this.tubeCount(); i++) {
         items.set(i, this.tubes.getItem(i));
      }
      Tubes.fitAll(housing, items);
   }

   @Override
   public ItemStack quickMoveStack(Player player, int index) {
      Slot slot = this.slots.get(index);
      if (!slot.hasItem()) {
         return ItemStack.EMPTY;
      }
      ItemStack moving = slot.getItem();
      ItemStack original = moving.copy();
      if (index < FIRST_INVENTORY_SLOT) {
         if (!this.moveItemStackTo(moving, FIRST_INVENTORY_SLOT, this.slots.size(), true)) {
            return ItemStack.EMPTY;
         }
      } else {
         boolean moved = false;
         if (NightVisionGoggleSlot.isValidStack(moving) && !Bridge.isBridge(moving)) {
            Slot target = this.slots.get(HOUSING_SLOT);
            moved = !target.hasItem() && this.moveItemStackTo(moving, HOUSING_SLOT, HOUSING_SLOT + 1, false);
         } else if (Tubes.isTube(moving)) {
            // One tube into the first free tube slot of the housing.
            for (int i = FIRST_TUBE_SLOT; i < FIRST_INVENTORY_SLOT && !moved; i++) {
               Slot target = this.slots.get(i);
               if (target.isActive() && !target.hasItem() && target.mayPlace(moving)) {
                  target.setByPlayer(moving.split(1));
                  moved = true;
               }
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
   public void removed(Player player) {
      super.removed(player);
      // Give the housing back (its tubes are inside it).
      this.access.execute((level, pos) -> this.clearContainer(player, this.housing));
   }

   @Override
   public boolean stillValid(Player player) {
      return stillValid(this.access, player, RealisticNightVisionItems.NVG_WORKBENCH.get());
   }

   /** A tube slot of one layout: only there while a housing with that many tubes is in the bench. */
   private final class TubeSlot extends Slot {
      private final int layoutTubes;

      TubeSlot(SimpleContainer container, int index, int x, int y, int layoutTubes) {
         super(container, index, x, y);
         this.layoutTubes = layoutTubes;
      }

      @Override
      public boolean mayPlace(ItemStack stack) {
         return Tubes.isTube(stack) && this.isActive();
      }

      @Override
      public int getMaxStackSize() {
         return 1;
      }

      @Override
      public boolean isActive() {
         return NvgWorkbenchMenu.this.tubeCount() == this.layoutTubes;
      }
   }
}
