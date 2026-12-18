package com.victoryfirestudios.realisticnightvision.npc.nightvision;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import noppes.npcs.entity.EntityNPCInterface;

/**
 * The "Night vision" AI option: in the dark (night, caves) an NPC without night vision goggles only spots enemies
 * within its dark range; one wearing goggles flips them down and keeps its normal aggro range. In the light every
 * NPC uses its normal aggro range.
 *
 * <p>Darkness and goggles are checked about once a second per NPC (spread over ticks) and cached, so the target
 * search, which asks for the range for every candidate, stays cheap.
 */
public final class NpcNightVision {
    /** Light level (block light or night-darkened sky light, whichever is higher) at or below which it is "dark". */
    public static final int DARK_LIGHT = 7;
    private static final int CHECK_INTERVAL = 20;


    private NpcNightVision() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, NpcNightVision::onEntityTick);
    }

    private static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof EntityNPCInterface npc && !npc.level().isClientSide
                && (npc.tickCount + npc.getId()) % CHECK_INTERVAL == 0) {
            update(npc);
        }
    }

    private static void update(EntityNPCInterface npc) {
        NpcNightVisionSettings settings = (NpcNightVisionSettings) npc.ais;
        boolean goggles = GoggleCompat.wearsGoggles(npc);
        if (!settings.npccompat$nightVision() || npc.isKilled()) {
            settings.npccompat$setState(false, false);
            if (goggles) {
                GoggleCompat.setDeployed(npc, false);
            }
            return;
        }
        boolean dark = isDark(npc);
        settings.npccompat$setState(dark, goggles);
        if (goggles) {
            GoggleCompat.setDeployed(npc, dark);
        }
    }

    private static boolean isDark(EntityNPCInterface npc) {
        BlockPos eyes = BlockPos.containing(npc.getEyePosition());
        return npc.level().getMaxLocalRawBrightness(eyes) <= DARK_LIGHT;
    }

    /**
     * The range the NPC spots enemies at: its normal aggro range, except in the dark without goggles, where it drops
     * to the dark range (never above the normal range). Goggles keep the normal range in the dark.
     */
    public static double detectionRange(EntityNPCInterface npc, double normal) {
        NpcNightVisionSettings settings = (NpcNightVisionSettings) npc.ais;
        if (!settings.npccompat$nightVision() || !settings.npccompat$inDark() || settings.npccompat$goggles()) {
            return normal;
        }
        return Math.min(normal, settings.npccompat$darkRange());
    }
}
