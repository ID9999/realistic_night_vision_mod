package com.victoryfirestudios.realisticnightvision.npc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Point Blank only draws a gun when the entity currently being rendered is a player: {@code getPlayer} returns
 * null for anything else (NPCs, mobs), and {@code renderByItem} then draws nothing. That also hides gun icons in
 * screens that render a non-player entity, like the Custom NPCs inventory screen.
 *
 * <p>When there is no player, use the local player as a stand-in. Point Blank only needs it to look up the gun's
 * client state (keyed by the gun's own id), so the gun renders in its normal resting pose.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.client.render.GunItemRenderer", remap = false)
public abstract class PointBlankGunRendererMixin {
    @Inject(
            method = "getPlayer(Lnet/minecraft/world/item/ItemDisplayContext;)Lnet/minecraft/world/entity/player/Player;",
            at = @At("RETURN"),
            cancellable = true,
            require = 0,
            remap = false)
    private void npccompat$standInForNonPlayers(ItemDisplayContext context, CallbackInfoReturnable<Player> cir) {
        if (cir.getReturnValue() == null) {
            Player local = Minecraft.getInstance().player;
            if (local != null) {
                cir.setReturnValue(local);
            }
        }
    }
}
