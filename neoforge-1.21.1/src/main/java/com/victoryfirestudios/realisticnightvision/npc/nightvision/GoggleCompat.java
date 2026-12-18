package com.victoryfirestudios.realisticnightvision.npc.nightvision;

import com.victoryfirestudios.realisticnightvision.GogglePoseNetwork;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import net.minecraft.world.entity.LivingEntity;

/** The mod's goggle calls, for NPCs. */
final class GoggleCompat {
    private GoggleCompat() {
    }

    /** Goggles on the head or in the Curios "nvg" slot. */
    static boolean wearsGoggles(LivingEntity npc) {
        return !NightVisionGoggleSlot.wornStack(npc).isEmpty();
    }

    /** Flips the worn goggles down or up for everyone watching (no-op when nothing changes). */
    static void setDeployed(LivingEntity npc, boolean deployed) {
        GogglePoseNetwork.setDeployed(npc, deployed);
    }
}
