package com.victoryfirestudios.realisticnightvision;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The tube calibrator: one slot for an unfinished tube, one for diamonds. Pick a spec grade and calibrate: the
 * diamonds are used up and the tube comes out as a working tube with its own (somewhat random) specs in that grade.
 */
public final class TubeCalibratorMenu extends AbstractContainerMenu {
   private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RealisticNightVision.MODID);
   public static final Supplier<MenuType<TubeCalibratorMenu>> TYPE = MENUS.register(
      "tube_calibrator", () -> IMenuTypeExtension.create((id, inventory, buffer) -> new TubeCalibratorMenu(id, inventory, ContainerLevelAccess.NULL))
   );

   /** Layout (shared with the screen). */
   public static final int WIDTH = 248;
   public static final int HEIGHT = 228;
   public static final int TUBE_X = 34;
   public static final int TUBE_Y = 36;
   public static final int DIAMOND_X = 20;
   public static final int DIAMOND_Y = 68;
   public static final int GOLD_X = 48;
   public static final int GOLD_Y = 68;
   public static final int GRADE_X = 92;
   public static final int GRADE_Y = 21;
   public static final int GRADE_WIDTH = 148;
   public static final int GRADE_HEIGHT = 10;
   public static final int PROCESS_X = 8;
   public static final int PROCESS_Y = 94;
   public static final int PROCESS_WIDTH = 78;
   public static final int PROCESS_HEIGHT = 16;
   public static final int INVENTORY_X = 44;
   public static final int INVENTORY_Y = 146;
   /** Menu button id that starts the calibration (ids below are grade selections). */
   public static final int PROCESS_BUTTON = 100;

   private final ContainerLevelAccess access;
   private final SimpleContainer input = new SimpleContainer(3);
   private final DataSlot selected = DataSlot.standalone();

   public TubeCalibratorMenu(int id, Inventory inventory, ContainerLevelAccess access) {
      super(TYPE.get(), id);
      this.access = access;
      this.selected.set(-1);
      this.addDataSlot(this.selected);
      this.addSlot(new Slot(this.input, 0, TUBE_X, TUBE_Y) {
         @Override
         public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof UnfinishedTubeItem;
         }

         @Override
         public int getMaxStackSize() {
            return 1;
         }
      });
      this.addSlot(new Slot(this.input, 1, DIAMOND_X, DIAMOND_Y) {
         @Override
         public boolean mayPlace(ItemStack stack) {
            return stack.is(Items.DIAMOND);
         }
      });
      this.addSlot(new Slot(this.input, 2, GOLD_X, GOLD_Y) {
         @Override
         public boolean mayPlace(ItemStack stack) {
            return stack.is(Items.GOLD_INGOT);
         }
      });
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

   /** Selected grade (-1: none). */
   public int selectedGrade() {
      return this.selected.get();
   }

   public ItemStack tube() {
      return this.input.getItem(0);
   }

   public int diamonds() {
      return this.input.getItem(1).is(Items.DIAMOND) ? this.input.getItem(1).getCount() : 0;
   }

   public int gold() {
      return this.input.getItem(2).is(Items.GOLD_INGOT) ? this.input.getItem(2).getCount() : 0;
   }

   /** Whether the grade can be chosen for the tube in the calibrator (any grade while no tube is in). */
   public boolean available(int grade) {
      return !(this.tube().getItem() instanceof UnfinishedTubeItem unfinished) || TubeGrade.byIndex(grade).availableFor(unfinished.phosphor());
   }

   /** An unfinished tube, a grade available for it and enough diamonds and gold. */
   public boolean canCalibrate() {
      int grade = this.selected.get();
      return this.tube().getItem() instanceof UnfinishedTubeItem && grade >= 0 && grade < TubeGrade.values().length && this.available(grade)
         && this.diamonds() >= TubeGrade.byIndex(grade).cost() && this.gold() >= TubeGrade.byIndex(grade).goldCost();
   }

   @Override
   public boolean clickMenuButton(Player player, int id) {
      if (id >= 0 && id < TubeGrade.values().length && this.available(id)) {
         this.selected.set(id);
         return true;
      }
      if (id == PROCESS_BUTTON && this.canCalibrate()) {
         if (!player.level().isClientSide) {
            this.calibrate(player);
         }
         return true;
      }
      return false;
   }

   private void calibrate(Player player) {
      TubeGrade grade = TubeGrade.byIndex(this.selected.get());
      UnfinishedTubeItem unfinished = (UnfinishedTubeItem)this.tube().getItem();
      ItemStack tube = new ItemStack(unfinished.phosphor() == NightVisionGoggleType.Phosphor.WHITE
         ? RealisticNightVisionItems.IMAGE_INTENSIFIER_WHITE.get() : RealisticNightVisionItems.IMAGE_INTENSIFIER.get());
      grade.roll(player.getRandom()).store(tube);
      this.input.getItem(1).shrink(grade.cost());
      this.input.getItem(2).shrink(grade.goldCost());
      this.input.setItem(0, tube);
      this.input.setChanged();
      this.access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.4F, 1.6F));
      this.broadcastChanges();
   }

   @Override
   public ItemStack quickMoveStack(Player player, int index) {
      Slot slot = this.slots.get(index);
      if (!slot.hasItem()) {
         return ItemStack.EMPTY;
      }
      ItemStack moving = slot.getItem();
      ItemStack original = moving.copy();
      if (index < 3) {
         if (!this.moveItemStackTo(moving, 3, this.slots.size(), true)) {
            return ItemStack.EMPTY;
         }
      } else if (moving.getItem() instanceof UnfinishedTubeItem) {
         if (this.slots.get(0).hasItem()) {
            return ItemStack.EMPTY;
         }
         this.slots.get(0).setByPlayer(moving.split(1));
      } else if (moving.is(Items.DIAMOND)) {
         if (!this.moveItemStackTo(moving, 1, 2, false)) {
            return ItemStack.EMPTY;
         }
      } else if (moving.is(Items.GOLD_INGOT)) {
         if (!this.moveItemStackTo(moving, 2, 3, false)) {
            return ItemStack.EMPTY;
         }
      } else {
         return ItemStack.EMPTY;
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
      this.access.execute((level, pos) -> this.clearContainer(player, this.input));
   }

   @Override
   public boolean stillValid(Player player) {
      return stillValid(this.access, player, RealisticNightVisionItems.TUBE_CALIBRATOR.get());
   }
}
