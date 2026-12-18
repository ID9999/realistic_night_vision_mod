package com.victoryfirestudios.realisticnightvision.port;

import net.minecraft.server.level.ServerPlayer;

public final class PacketDistributor {
   private PacketDistributor() {
   }

   public static void sendToServer(CustomPacketPayload payload) {
      PayloadRegistrar.CHANNEL.sendToServer(PayloadRegistrar.message(payload));
   }

   public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
      PayloadRegistrar.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), PayloadRegistrar.message(payload));
   }

   public static void sendToAllPlayers(CustomPacketPayload payload) {
      net.minecraft.server.MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
      if (server != null) {
         for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (PayloadRegistrar.hasChannel(player.connection, payload.type())) {
               sendToPlayer(player, payload);
            }
         }
      }
   }
}