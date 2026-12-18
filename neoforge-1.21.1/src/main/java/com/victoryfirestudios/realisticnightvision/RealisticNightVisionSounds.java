package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RealisticNightVisionSounds {
   private static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(Registries.SOUND_EVENT, "realisticnightvision");
   public static final DeferredHolder<SoundEvent, SoundEvent> SWITCH_MODE = SOUND_EVENTS.register(
      "switch_mode", () -> SoundEvent.createVariableRangeEvent(id("switch_mode"))
   );

   private RealisticNightVisionSounds() {
   }

   public static void register(IEventBus modEventBus) {
      SOUND_EVENTS.register(modEventBus);
   }

   private static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath("realisticnightvision", path);
   }
}
