package com.victoryfirestudios.realisticnightvision.npc.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import noppes.npcs.ai.target.NpcNearestAttackableTargetGoal;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Custom NPCs only searches for targets within the NPC's follow range, which is the global navigation range from its
 * config ({@code NpcNavRange}, 32 by default), not the NPC's aggro range. So an aggro range above 32 silently acted
 * as 32. Search (and keep a target) out to the aggro range instead; the aggro-range check itself stays as it was.
 */
@Mixin(value = NpcNearestAttackableTargetGoal.class, remap = false)
public abstract class NpcTargetGoalMixin extends NearestAttackableTargetGoal<LivingEntity> {
    protected NpcTargetGoalMixin(Mob mob, Class<LivingEntity> targetType, boolean mustSee) {
        super(mob, targetType, mustSee);
    }

    @Override
    protected double getFollowDistance() {
        double follow = super.getFollowDistance();
        if (this.mob instanceof EntityNPCInterface npc) {
            return Math.max(follow, npc.stats.aggroRange);
        }
        return follow;
    }
}
