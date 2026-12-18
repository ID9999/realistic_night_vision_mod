package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The quality of the night vision image, the same for everyone in the world: saved with it, sent to every player, and
 * changed with the NVG quality controller (same rights as the darkness controller).
 */
public final class WorldNvgQuality {
   private static final String DATA_NAME = "realisticnightvision_nvg_quality";
   private static volatile NvgQuality client = NvgQuality.HIGH;

   private WorldNvgQuality() {
   }

   /** Client: the values of the world the player is in. */
   public static NvgQuality client() {
      return client;
   }

   /** Client: use these values (from the server, or as a preview while the controller screen is open). */
   public static void setClient(NvgQuality quality) {
      client = quality;
   }

   public static void resetClient() {
      client = NvgQuality.HIGH;
   }

   public static void register(IEventBus modEventBus) {
      modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
         PayloadRegistrar registrar = event.registrar("1").optional();
         registrar.playToClient(Sync.TYPE, Sync.STREAM_CODEC, (packet, context) -> setClient(packet.quality));
         registrar.playToServer(Change.TYPE, Change.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender && WorldDarkness.canChange(sender)) {
               Data data = data(sender.server);
               data.quality = packet.quality;
               data.setDirty();
               PacketDistributor.sendToAllPlayers(new Sync(data.quality));
            }
         });
      });
      NeoForge.EVENT_BUS.register(new WorldNvgQuality.QualityEvents());
   }

   /** Client: ask the server to change it for the world. */
   public static void sendChange(ICommonPacketListener connection, NvgQuality quality) {
      if (connection.hasChannel(Change.TYPE)) {
         PacketDistributor.sendToServer(new Change(quality));
      }
   }

   private static Data data(MinecraftServer server) {
      return server.overworld().getDataStorage().computeIfAbsent(Data.FACTORY, DATA_NAME);
   }

   /** The name must differ from other listeners' (Forge 1.20.1 names its handlers by simple class name). */
   public static final class QualityEvents {
      @SubscribeEvent
      public void loggedIn(PlayerLoggedInEvent event) {
         if (event.getEntity() instanceof ServerPlayer player && player.connection.hasChannel(Sync.TYPE)) {
            PacketDistributor.sendToPlayer(player, new Sync(data(player.server).quality));
         }
      }
   }

   private static final class Data extends SavedData {
      static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
      NvgQuality quality = NvgQuality.HIGH;

      static Data load(CompoundTag tag, HolderLookup.Provider registries) {
         Data data = new Data();
         if (tag.contains("features")) {
            data.quality = new NvgQuality(tag.getFloat("blur"), tag.getFloat("noise"), tag.getInt("features"));
         }
         return data;
      }

      @Override
      public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
         tag.putFloat("blur", this.quality.blur());
         tag.putFloat("noise", this.quality.noise());
         tag.putInt("features", this.quality.features());
         return tag;
      }
   }

   private static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath(RealisticNightVision.MODID, path);
   }

   private static void write(FriendlyByteBuf buffer, NvgQuality quality) {
      buffer.writeFloat(quality.blur());
      buffer.writeFloat(quality.noise());
      buffer.writeVarInt(quality.features());
   }

   private static NvgQuality read(FriendlyByteBuf buffer) {
      return new NvgQuality(buffer.readFloat(), buffer.readFloat(), buffer.readVarInt());
   }

   private record Sync(NvgQuality quality) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<Sync> TYPE = new CustomPacketPayload.Type<>(id("world_nvg_quality"));
      static final StreamCodec<FriendlyByteBuf, Sync> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> write(buffer, packet.quality), buffer -> new Sync(read(buffer)));

      @Override
      public CustomPacketPayload.Type<Sync> type() {
         return TYPE;
      }
   }

   private record Change(NvgQuality quality) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<Change> TYPE = new CustomPacketPayload.Type<>(id("change_world_nvg_quality"));
      static final StreamCodec<FriendlyByteBuf, Change> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> write(buffer, packet.quality), buffer -> new Change(read(buffer)));

      @Override
      public CustomPacketPayload.Type<Change> type() {
         return TYPE;
      }
   }
}
