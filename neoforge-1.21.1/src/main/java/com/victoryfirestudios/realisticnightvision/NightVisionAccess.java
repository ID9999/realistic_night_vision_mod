package com.victoryfirestudios.realisticnightvision;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * "Does this player currently see through night vision?" - usable from common code on both sides.
 * Used to make infrared-only bonuses (e.g. an IR laser's accuracy) depend on night vision.
 */
public final class NightVisionAccess {
   /** Set by the client: true while the local player's goggle / night vision effect is active. */
   @Nullable
   private static BooleanSupplier clientNightVision;
   /** Set by the client: the local player when called on the client thread, otherwise null. */
   @Nullable
   private static Supplier<Player> clientThreadPlayer;

   private NightVisionAccess() {
   }

   public static void setClientHooks(BooleanSupplier nightVision, Supplier<Player> threadPlayer) {
      clientNightVision = nightVision;
      clientThreadPlayer = threadPlayer;
   }

   public static boolean hasNightVision(Player player) {
      if (player instanceof ServerPlayer serverPlayer) {
         if (serverPlayer.hasEffect(MobEffects.NIGHT_VISION)) {
            return true;
         }
         return NightVisionGoggleType.fromStack(NightVisionGoggleSlot.wornStack(serverPlayer)) != null && GogglePoseNetwork.isDeployed(serverPlayer);
      }
      BooleanSupplier client = clientNightVision;
      return client != null && player.level().isClientSide() && client.getAsBoolean();
   }

   /**
    * Finds who is holding this exact item stack (in a hand) on the current logical side, or null.
    * Client thread: the local player. Server thread: any online player.
    */
   @Nullable
   public static Player findHolder(ItemStack stack) {
      Player localPlayer = clientThreadPlayer != null ? clientThreadPlayer.get() : null;
      if (localPlayer != null) {
         return holds(localPlayer, stack) ? localPlayer : null;
      }
      var server = ServerLifecycleHooks.getCurrentServer();
      if (server == null) {
         return null;
      }
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (holds(player, stack)) {
            return player;
         }
      }
      return null;
   }

   private static boolean holds(Player player, ItemStack stack) {
      return player.getMainHandItem() == stack || player.getOffhandItem() == stack;
   }
}
