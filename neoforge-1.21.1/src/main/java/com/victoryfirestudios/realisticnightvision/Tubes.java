package com.victoryfirestudios.realisticnightvision;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The image intensifier tubes fitted into a goggle housing (in the NVG workbench). Goggles without tubes are just the
 * housing. Each tube is a real item stack (with its own burnt-in blemishes), stored on the goggles in a data component,
 * so taking a tube out gives back exactly that tube.
 *
 * <p>Each tube feeds its own part of the view. The view geometry is in the overlay mask's texture pixels (328 wide,
 * optical centre at y = {@link #CENTRE_Y}), measured from the masks.
 */
public final class Tubes {
   public static final int MAX_SLOTS = 4;
   public static final float CENTRE_Y = 170.5F;
   /** Radius of "the whole view" (larger than any mask). */
   public static final float WHOLE = 400.0F;

   private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, RealisticNightVision.MODID);
   public static final Supplier<DataComponentType<ItemContainerContents>> COMPONENT = COMPONENTS.register(
      "tubes",
      () -> DataComponentType.<ItemContainerContents>builder()
         .persistent(ItemContainerContents.CODEC)
         .networkSynchronized(ItemContainerContents.STREAM_CODEC)
         .cacheEncoding()
         .build()
   );

   private Tubes() {
   }

   public static void register(IEventBus modEventBus) {
      COMPONENTS.register(modEventBus);
   }

   /** Tubes these goggles take: monocular and biocular one, binoculars two, panoramic four. */
   public static int slots(@Nullable NightVisionGoggleType type) {
      if (type == null) {
         return 0;
      }
      return switch (type.base()) {
         case PVS_14_MONOCULAR, PVS_7_BINOCULAR -> 1;
         // The bridge's "tubes" are those of its mounted monoculars, one per side.
         case PVS_31_BINOCULARS, RPNVG_PANNED, NVG_BRIDGE, ENVG_B -> 2;
         default -> 4;
      };
   }

   public static int slots(ItemStack goggles) {
      return slots(NightVisionGoggleType.fromStack(goggles));
   }

   public static boolean isTube(ItemStack stack) {
      return stack.getItem() instanceof ImageIntensifierItem;
   }

   @Nullable
   public static NightVisionGoggleType.Phosphor phosphor(ItemStack tube) {
      return tube.getItem() instanceof ImageIntensifierItem intensifier ? intensifier.phosphor() : null;
   }

   /** All tube slots (empty stacks where no tube is fitted), always {@link #MAX_SLOTS} long. */
   public static NonNullList<ItemStack> fittedAll(ItemStack goggles) {
      NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
      if (Bridge.isBridge(goggles)) {
         // The tube of each side's night vision monocular.
         for (int side = 0; side < Bridge.SIDES; side++) {
            ItemStack device = Bridge.device(goggles, side);
            if (Bridge.isNightVision(device)) {
               items.set(side, fittedAll(device).get(0));
            }
         }
         return items;
      }
      ItemContainerContents contents = goggles.get(COMPONENT.get());
      if (contents != null) {
         contents.copyInto(items);
      }
      return items;
   }

   public static ItemStack fitted(ItemStack goggles, int slot) {
      return slot >= 0 && slot < MAX_SLOTS ? fittedAll(goggles).get(slot) : ItemStack.EMPTY;
   }

   public static boolean hasTube(ItemStack goggles, int slot) {
      return slot < slots(goggles) && isTube(fitted(goggles, slot));
   }

   public static boolean hasAny(ItemStack goggles) {
      if (Bridge.isBridge(goggles)) {
         // Something to switch on: a monocular with a tube, or a thermal.
         for (int side = 0; side < Bridge.SIDES; side++) {
            ItemStack device = Bridge.device(goggles, side);
            if (Bridge.isThermal(device) || Bridge.isNightVision(device) && hasAny(device)) {
               return true;
            }
         }
         return false;
      }
      for (int slot = 0; slot < slots(goggles); slot++) {
         if (hasTube(goggles, slot)) {
            return true;
         }
      }
      return false;
   }

   public static void fitAll(ItemStack goggles, List<ItemStack> tubes) {
      if (Bridge.isBridge(goggles)) {
         return; // the bridge holds no tubes of its own
      }
      boolean any = false;
      for (ItemStack tube : tubes) {
         any |= !tube.isEmpty();
      }
      if (any) {
         goggles.set(COMPONENT.get(), ItemContainerContents.fromItems(tubes));
      } else {
         goggles.remove(COMPONENT.get());
      }
   }

   public static void fit(ItemStack goggles, int slot, ItemStack tube) {
      if (Bridge.isBridge(goggles)) {
         // Into that side's monocular (e.g. a tube's blemishes being updated).
         ItemStack device = Bridge.device(goggles, slot);
         if (Bridge.isNightVision(device)) {
            fit(device, 0, tube);
            Bridge.setDevice(goggles, slot, device);
         }
         return;
      }
      NonNullList<ItemStack> tubes = fittedAll(goggles);
      tubes.set(slot, tube);
      fitAll(goggles, tubes);
   }

   /** Translation key naming a tube slot (e.g. "left", "inner right"). */
   public static String slotKey(int slots, int slot) {
      String name = switch (slots) {
         case 1 -> "single";
         case 2 -> slot == 0 ? "left" : "right";
         default -> switch (slot) {
            case 0 -> "outer_left";
            case 1 -> "inner_left";
            case 2 -> "inner_right";
            default -> "outer_right";
         };
      };
      return "tooltip.realisticnightvision.tube." + name;
   }

   /** Where a tube's own circle is centred in the mask (x, texture pixels). Slot 0 is the left one on screen. */
   public static float centreX(NightVisionGoggleType type, int slot) {
      return switch (type.overlayProfile()) {
         case BINOCULAR -> slot == 0 ? 161.5F : 167.5F;
         case RPNVG_BINOCULAR -> slot == 0 ? 155.5F : 172.5F;
         case THREE_CIRCLE -> switch (slot) {
            case 0 -> 137.5F;
            case 3 -> 190.5F;
            default -> 164.0F;
         };
         default -> 164.5F;
      };
   }

   /**
    * Panoramic goggles: where (x, mask texture pixels) the outer tubes' images end and the centre's begins, the lines
    * between the circles drawn on the overlay. Null for goggles whose tube images mix where their circles overlap.
    */
   @Nullable
   public static float[] seams(NightVisionGoggleType type) {
      return type.overlayProfile() == NightVisionOverlayProfile.THREE_CIRCLE ? new float[]{150.0F, 180.0F} : null;
   }

   /** Radius of one tube's circle in the mask (texture pixels). */
   public static float radius(NightVisionGoggleType type) {
      return type.overlayProfile() == NightVisionOverlayProfile.BINOCULAR ? 20.5F : 19.5F;
   }

   /**
    * A part of the view and the fitted tubes that feed it (none: that part is black). Centre and radius in mask
    * texture pixels.
    */
   public record Area(float x, float y, float radius, int[] tubes, int thermal) {
      /** Not a tube but a thermal monocular's display: white hot or black hot. */
      public static final int THERMAL_NONE = 0;
      public static final int THERMAL_WHITE_HOT = 1;
      public static final int THERMAL_BLACK_HOT = 2;

      public Area(float x, float y, float radius, int[] tubes) {
         this(x, y, radius, tubes, THERMAL_NONE);
      }

      public boolean lit() {
         return this.tubes.length > 0;
      }

      public boolean isThermal() {
         return this.thermal != THERMAL_NONE;
      }

      public boolean contains(float textureX, float textureY) {
         return this.radius >= WHOLE || Math.hypot(textureX - this.x, textureY - this.y) <= this.radius;
      }
   }

   /**
    * How the view is split between the tubes: one tube fills the whole view; binoculars show each tube on its side
    * (both mixing where they overlap), and if one tube is missing the other eye still sees it all; panoramic goggles
    * show the outer tubes in the outer circles and the two inner tubes together in the centre.
    */
   public static List<Area> areas(ItemStack goggles) {
      List<Area> areas = new ArrayList<>();
      NightVisionGoggleType type = NightVisionGoggleType.fromStack(goggles);
      if (type == null) {
         return areas;
      }
      if (type == NightVisionGoggleType.NVG_BRIDGE) {
         return bridgeAreas(goggles);
      }
      int slots = slots(type);
      float r = radius(type);
      switch (slots) {
         case 1 -> areas.add(new Area(centreX(type, 0), CENTRE_Y, WHOLE, present(goggles, 0)));
         case 2 -> {
            boolean left = hasTube(goggles, 0);
            boolean right = hasTube(goggles, 1);
            if (left && right) {
               areas.add(new Area(centreX(type, 0), CENTRE_Y, r, new int[]{0}));
               areas.add(new Area(centreX(type, 1), CENTRE_Y, r, new int[]{1}));
            } else {
               float centre = (centreX(type, 0) + centreX(type, 1)) * 0.5F;
               areas.add(new Area(centre, CENTRE_Y, WHOLE, left ? new int[]{0} : right ? new int[]{1} : new int[0]));
            }
         }
         default -> {
            areas.add(new Area(centreX(type, 0), CENTRE_Y, r, present(goggles, 0)));
            areas.add(new Area(centreX(type, 1), CENTRE_Y, r, present(goggles, 1, 2)));
            areas.add(new Area(centreX(type, 3), CENTRE_Y, r, present(goggles, 3)));
         }
      }
      return areas;
   }

   /**
    * The bridge's view: one device fills a monocular's view; two each have their circle of a binocular's view (a night
    * vision one shows its tube, a thermal one its display, which lies over the night vision where they overlap).
    */
   private static List<Area> bridgeAreas(ItemStack bridge) {
      List<Area> areas = new ArrayList<>();
      boolean single = Bridge.monocularView(bridge);
      for (int side = 0; side < Bridge.SIDES; side++) {
         ItemStack device = Bridge.device(bridge, side);
         if (!Bridge.isDevice(device)) {
            continue;
         }
         float x = Bridge.circleX(bridge, side);
         float radius = Bridge.circleRadius(bridge);
         if (Bridge.isThermal(device)) {
            areas.add(new Area(x, CENTRE_Y, radius, new int[0], Bridge.blackHot(device) ? Area.THERMAL_BLACK_HOT : Area.THERMAL_WHITE_HOT));
         } else {
            areas.add(new Area(x, CENTRE_Y, single ? WHOLE : radius, hasTube(bridge, side) ? new int[]{side} : new int[0]));
         }
      }
      return areas;
   }

   /** Where a thermal monocular's display sits in the mask (x, y, radius of its circle), or null: none on that side. */
   @Nullable
   public static Area thermalArea(ItemStack bridge, int side) {
      if (!Bridge.isThermal(Bridge.device(bridge, side))) {
         return null;
      }
      return new Area(Bridge.circleX(bridge, side), CENTRE_Y, Bridge.circleRadius(bridge), new int[0],
         Bridge.blackHot(Bridge.device(bridge, side)) ? Area.THERMAL_BLACK_HOT : Area.THERMAL_WHITE_HOT);
   }

   private static int[] present(ItemStack goggles, int... slots) {
      return java.util.Arrays.stream(slots).filter(slot -> hasTube(goggles, slot)).toArray();
   }
}
