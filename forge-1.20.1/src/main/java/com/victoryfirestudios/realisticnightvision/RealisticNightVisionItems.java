package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

public final class RealisticNightVisionItems {
   private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.ITEMS, "realisticnightvision");
   private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.BLOCKS, "realisticnightvision");
   public static final RegistryObject<Item> IMAGE_INTENSIFIER = ITEMS.register(
      "image_intensifier", () -> new ImageIntensifierItem(NightVisionGoggleType.Phosphor.GREEN, new Properties())
   );
   public static final RegistryObject<Item> IMAGE_INTENSIFIER_WHITE = ITEMS.register(
      "image_intensifier_white", () -> new ImageIntensifierItem(NightVisionGoggleType.Phosphor.WHITE, new Properties())
   );
   /** Tubes straight from crafting: calibrated to a spec grade in the tube calibrator before they work. */
   public static final RegistryObject<Item> UNFINISHED_IMAGE_INTENSIFIER = ITEMS.register(
      "unfinished_image_intensifier", () -> new UnfinishedTubeItem(NightVisionGoggleType.Phosphor.GREEN, new Properties())
   );
   public static final RegistryObject<Item> UNFINISHED_IMAGE_INTENSIFIER_WHITE = ITEMS.register(
      "unfinished_image_intensifier_white", () -> new UnfinishedTubeItem(NightVisionGoggleType.Phosphor.WHITE, new Properties())
   );
   /** Goggles: crafted as an empty housing, tubes are fitted in the NVG workbench. */
   public static final RegistryObject<Item> PVS_14_MONOCULAR = registerGoggles(NightVisionGoggleType.PVS_14_MONOCULAR);
   public static final RegistryObject<Item> PVS_31_BINOCULARS = registerGoggles(NightVisionGoggleType.PVS_31_BINOCULARS);
   public static final RegistryObject<Item> PVS_7_BINOCULAR = registerGoggles(NightVisionGoggleType.PVS_7_BINOCULAR);
   public static final RegistryObject<Item> RPNVG_PANNED = registerGoggles(NightVisionGoggleType.RPNVG_PANNED);
   public static final RegistryObject<Item> GPNVG_18 = registerGoggles(NightVisionGoggleType.GPNVG_18);
   public static final RegistryObject<Item> FPANO = registerGoggles(NightVisionGoggleType.FPANO);
   public static final RegistryObject<Item> ENVG_B = registerGoggles(NightVisionGoggleType.ENVG_B);
   /** Dual bridge mount: worn like goggles, carries two monoculars (set up in the goggle settings). */
   public static final RegistryObject<Item> NVG_BRIDGE = registerGoggles(NightVisionGoggleType.NVG_BRIDGE);
   /** Skeet IR thermal monocular: only works on the dual bridge mount. */
   public static final RegistryObject<Item> SKEET_IR = ITEMS.register("skeet_ir", () -> new SkeetIrItem(new Properties().stacksTo(1)));
   /** PAS-29B ECOTI: thermal clip-on imager, fitted to goggles in the goggle settings. */
   public static final RegistryObject<Item> PAS29B_ECOTI = ITEMS.register("pas29b_ecoti", () -> new com.victoryfirestudios.realisticnightvision.port.HeldModelItem(new Properties().stacksTo(1)));
   /** Thermal sensors: the higher the resolution, the more expensive. */
   public static final RegistryObject<Item> THERMAL_SENSOR_256 = ITEMS.register(
      "thermal_sensor_256", () -> new ThermalSensorItem(256, 192, 30, new Properties())
   );
   public static final RegistryObject<Item> THERMAL_SENSOR_384 = ITEMS.register(
      "thermal_sensor_384", () -> new ThermalSensorItem(384, 288, 60, new Properties())
   );
   public static final RegistryObject<Item> THERMAL_SENSOR_640 = ITEMS.register(
      "thermal_sensor_640", () -> new ThermalSensorItem(640, 512, 60, new Properties())
   );
   /** Handheld flashlight: right-click to switch it on, shines from either hand. */
   public static final RegistryObject<Item> FLASHLIGHT = ITEMS.register("flashlight", () -> new FlashlightItem(false, new Properties().stacksTo(1)));
   /** Handheld IR laser: switched like the flashlight, its beam only shows through night vision. */
   public static final RegistryObject<Item> IR_LASER = ITEMS.register("ir_laser", () -> new FlashlightItem(true, new Properties().stacksTo(1)));
   /** Darkness controller: creative only, sets how dark the world gets for everyone. */
   public static final RegistryObject<Item> NVG_QUALITY_CONTROLLER = ITEMS.register(
      "nvg_quality_controller", () -> new NvgQualityControllerItem(new Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC))
   );
   public static final RegistryObject<Item> DARKNESS_CONTROLLER = ITEMS.register(
      "darkness_controller", () -> new DarknessControllerItem(new Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC))
   );
   /** NVG workbench: fits image intensifier tubes into goggle housings. */
   public static final RegistryObject<Block> NVG_WORKBENCH = BLOCKS.register(
      "nvg_workbench",
      () -> new NvgWorkbenchBlock(
         BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
      )
   );
   public static final RegistryObject<BlockItem> NVG_WORKBENCH_ITEM = ITEMS.register(NVG_WORKBENCH.getId().getPath(), () -> new BlockItem(NVG_WORKBENCH.get(), new Properties()));
   /** Tube calibrator: turns unfinished tubes into working ones of a chosen spec grade. */
   public static final RegistryObject<Block> TUBE_CALIBRATOR = BLOCKS.register(
      "tube_calibrator",
      () -> new TubeCalibratorBlock(
         BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
      )
   );
   public static final RegistryObject<BlockItem> TUBE_CALIBRATOR_ITEM = ITEMS.register(TUBE_CALIBRATOR.getId().getPath(), () -> new BlockItem(TUBE_CALIBRATOR.get(), new Properties()));

   private RealisticNightVisionItems() {
   }

   public static void register(IEventBus modEventBus) {
      BLOCKS.register(modEventBus);
      ITEMS.register(modEventBus);
   }

   /** All goggle items, in display order. */
   public static Item[] goggles() {
      return new Item[]{PVS_14_MONOCULAR.get(), PVS_31_BINOCULARS.get(), PVS_7_BINOCULAR.get(), RPNVG_PANNED.get(), GPNVG_18.get(), FPANO.get(), ENVG_B.get()};
   }

   private static RegistryObject<Item> registerGoggles(NightVisionGoggleType type) {
      return ITEMS.register(type.id(), () -> new NightVisionGoggleItem(type, new Properties().stacksTo(1)));
   }
}
