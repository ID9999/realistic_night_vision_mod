package com.victoryfirestudios.realisticnightvision.npc.mixin;

import com.victoryfirestudios.realisticnightvision.npc.nightvision.NpcNightVisionSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import noppes.npcs.entity.data.DataAI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stores the night vision settings in Custom NPCs' AI data. DataAI writes into the NPC's own save tag and is also
 * what the AI tab sends back and forth, so this covers saving, cloning and the GUI in one place.
 */
@Mixin(value = DataAI.class, remap = false)
public abstract class DataAIMixin implements NpcNightVisionSettings {
    @Unique
    private static final String npccompat$KEY_ENABLED = "NpcCompatNightVision";
    @Unique
    private static final String npccompat$KEY_DARK_RANGE = "NpcCompatDarkRange";

    @Unique
    private boolean npccompat$enabled;
    @Unique
    private int npccompat$darkRange = DEFAULT_DARK_RANGE;
    @Unique
    private boolean npccompat$inDark;
    @Unique
    private boolean npccompat$goggles;

    @Inject(method = "save(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"), remap = false)
    private void npccompat$save(CompoundTag compound, CallbackInfoReturnable<CompoundTag> cir) {
        compound.putBoolean(npccompat$KEY_ENABLED, this.npccompat$enabled);
        compound.putInt(npccompat$KEY_DARK_RANGE, this.npccompat$darkRange);
    }

    @Inject(method = "readToNBT(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("RETURN"), remap = false)
    private void npccompat$load(CompoundTag compound, CallbackInfo ci) {
        // Missing keys (NPCs saved before this mod) keep the defaults.
        if (compound.contains(npccompat$KEY_ENABLED)) {
            this.npccompat$enabled = compound.getBoolean(npccompat$KEY_ENABLED);
        }
        if (compound.contains(npccompat$KEY_DARK_RANGE)) {
            this.npccompat$setDarkRange(compound.getInt(npccompat$KEY_DARK_RANGE));
        }
    }

    @Override
    public boolean npccompat$nightVision() {
        return this.npccompat$enabled;
    }

    @Override
    public void npccompat$setNightVision(boolean enabled) {
        this.npccompat$enabled = enabled;
    }

    @Override
    public int npccompat$darkRange() {
        return this.npccompat$darkRange;
    }

    @Override
    public void npccompat$setDarkRange(int range) {
        this.npccompat$darkRange = Mth.clamp(range, 1, MAX_RANGE);
    }

    @Override
    public boolean npccompat$inDark() {
        return this.npccompat$inDark;
    }

    @Override
    public boolean npccompat$goggles() {
        return this.npccompat$goggles;
    }

    @Override
    public void npccompat$setState(boolean inDark, boolean goggles) {
        this.npccompat$inDark = inDark;
        this.npccompat$goggles = goggles;
    }
}
