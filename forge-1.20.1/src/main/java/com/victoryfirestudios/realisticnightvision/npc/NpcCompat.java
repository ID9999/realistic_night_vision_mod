package com.victoryfirestudios.realisticnightvision.npc;

import com.victoryfirestudios.realisticnightvision.npc.curios.CuriosSupport;
import com.victoryfirestudios.realisticnightvision.npc.nightvision.NpcNightVision;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;

/**
 * Optional Custom NPCs integration (formerly the separate npccompat mod). Only {@link #isLoaded()} and
 * {@link #init} may be called without Custom NPCs; {@link NpcMixinPlugin} keeps the mixins off without it.
 * Saved keys and the npccompat namespace are unchanged, so existing NPCs keep their settings.
 */
public final class NpcCompat {
    public static final boolean CURIOS = ModList.get().isLoaded("curios");

    private NpcCompat() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded("customnpcs");
    }

    public static void init(IEventBus modBus) {
        if (!isLoaded()) {
            return;
        }
        NpcNightVision.init();
        if (CURIOS) {
            CuriosSupport.init(modBus);
        }
    }
}
