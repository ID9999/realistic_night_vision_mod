package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.RealisticNightVisionClient;
import net.minecraftforge.eventbus.api.IEventBus;

public final class RealisticNightVisionClientBootstrap {
   private RealisticNightVisionClientBootstrap() {
   }

   public static void init(IEventBus modEventBus) {
      new RealisticNightVisionClient(modEventBus);
   }
}
