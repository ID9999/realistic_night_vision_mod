package com.victoryfirestudios.realisticnightvision;

import com.victoryfirestudios.realisticnightvision.client.RealisticNightVisionClientBootstrap;
import com.mojang.logging.LogUtils;
import com.victoryfirestudios.realisticnightvision.npc.NpcCompat;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod("realisticnightvision")
public class RealisticNightVision {
   public static final Logger LOGGER = LogUtils.getLogger();
   public static final String MODID = "realisticnightvision";

   public RealisticNightVision(IEventBus modEventBus) {
      RealisticNightVisionItems.register(modEventBus);
      Tubes.register(modEventBus);
      Bridge.register(modEventBus);
      GoggleSettingsMenu.register(modEventBus);
      NvgWorkbenchMenu.register(modEventBus);
      TubeCalibratorMenu.register(modEventBus);
      RealisticNightVisionSounds.register(modEventBus);
      GogglePoseNetwork.register(modEventBus);
      WorldDarkness.register(modEventBus);
      WorldNvgQuality.register(modEventBus);
      FlashlightItem.register(modEventBus);
      NpcCompat.init(modEventBus);
      NeoForge.EVENT_BUS.register(new RealisticNightVisionEvents());
      if (FMLEnvironment.dist.isClient()) {
         RealisticNightVisionClientBootstrap.init(modEventBus);
      }
   }
}
