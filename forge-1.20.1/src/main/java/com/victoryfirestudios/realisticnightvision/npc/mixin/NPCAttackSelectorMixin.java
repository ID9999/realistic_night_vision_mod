package com.victoryfirestudios.realisticnightvision.npc.mixin;

import com.victoryfirestudios.realisticnightvision.npc.nightvision.NpcNightVision;
import noppes.npcs.ai.selector.NPCAttackSelector;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Custom NPCs only targets entities within its aggro range; use the night vision range in the dark instead. */
@Mixin(value = NPCAttackSelector.class, remap = false)
public abstract class NPCAttackSelectorMixin {
    @Shadow(remap = false)
    private EntityNPCInterface npc;

    @ModifyArg(
            method = "isEntityApplicable(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnoppes/npcs/entity/EntityNPCInterface;isInRange(Lnet/minecraft/world/entity/Entity;D)Z",
                    ordinal = 0),
            index = 1,
            remap = false)
    private double npccompat$nightRange(double aggroRange) {
        return NpcNightVision.detectionRange(this.npc, aggroRange);
    }
}
