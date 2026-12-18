package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * How dark the world gets, the same for everyone in it: saved with the world, sent to every player, and changed with
 * the darkness controller (creative only, operators only).
 */
public final class WorldDarkness {
   /** Share of brightness taken away in total darkness: 0 = no darkening, 1 = pitch black. */
   public static final float DEFAULT_DARKNESS = 0.9F;
   /** Light level (0-15) from which things look normal again. */
   public static final float DEFAULT_FULL_LIGHT = 10.5F;
   public static final float MIN_FULL_LIGHT = 1.0F;
   public static final float MAX_FULL_LIGHT = 15.0F;
   private static final String DATA_NAME = "realisticnightvision_darkness";

   /** Client side: the values of the world the player is in. */
   private static volatile float clientDarkness = DEFAULT_DARKNESS;
   private static volatile float clientFullLight = DEFAULT_FULL_LIGHT;

   private WorldDarkness() {
   }

   public static float darkness() {
      return clientDarkness;
   }

   public static float fullLight() {
      return clientFullLight;
   }

   /** Client: use these values (from the server, or as a preview while the controller screen is open). */
   public static void setClient(float darkness, float fullLight) {
      clientDarkness = clampDarkness(darkness);
      clientFullLight = clampFullLight(fullLight);
   }

   /** Client: back to the defaults (left the world, or a server without this mod). */
   public static void resetClient() {
      setClient(DEFAULT_DARKNESS, DEFAULT_FULL_LIGHT);
   }

   public static float clampDarkness(float value) {
      return Float.isFinite(value) ? Mth.clamp(value, 0.0F, 1.0F) : DEFAULT_DARKNESS;
   }

   public static float clampFullLight(float value) {
      return Float.isFinite(value) ? Mth.clamp(value, MIN_FULL_LIGHT, MAX_FULL_LIGHT) : DEFAULT_FULL_LIGHT;
   }

   /** Who may change it: operators, or the owner of a single player world (even without cheats), in creative. */
   public static boolean canChange(ServerPlayer player) {
      MinecraftServer server = player.getServer();
      return player.isCreative() && (player.hasPermissions(2) || server != null && server.isSingleplayerOwner(player.getGameProfile()));
   }

   public static void register(IEventBus modEventBus) {
      modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
         PayloadRegistrar registrar = event.registrar("1").optional();
         registrar.playToClient(Sync.TYPE, Sync.STREAM_CODEC, (packet, context) -> setClient(packet.darkness, packet.fullLight));
         registrar.playToServer(Change.TYPE, Change.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender && canChange(sender)) {
               Data data = data(sender.server);
               data.darkness = clampDarkness(packet.darkness);
               data.fullLight = clampFullLight(packet.fullLight);
               data.setDirty();
               PacketDistributor.sendToAllPlayers(new Sync(data.darkness, data.fullLight));
            }
         });
      });
      NeoForge.EVENT_BUS.register(new WorldDarkness.Events());
   }

   /** Client: ask the server to change the world's darkness. */
   public static void sendChange(net.neoforged.neoforge.common.extensions.ICommonPacketListener connection, float darkness, float fullLight) {
      if (connection.hasChannel(Change.TYPE)) {
         PacketDistributor.sendToServer(new Change(darkness, fullLight));
      }
   }

   private static Data data(MinecraftServer server) {
      return server.overworld().getDataStorage().computeIfAbsent(Data.FACTORY, DATA_NAME);
   }

   public static final class Events {
      @SubscribeEvent
      public void loggedIn(PlayerLoggedInEvent event) {
         if (event.getEntity() instanceof ServerPlayer player && player.connection.hasChannel(Sync.TYPE)) {
            Data data = data(player.server);
            PacketDistributor.sendToPlayer(player, new Sync(data.darkness, data.fullLight));
         }
      }
   }

   private static final class Data extends SavedData {
      static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
      float darkness = DEFAULT_DARKNESS;
      float fullLight = DEFAULT_FULL_LIGHT;

      static Data load(CompoundTag tag, HolderLookup.Provider registries) {
         Data data = new Data();
         if (tag.contains("darkness")) {
            data.darkness = clampDarkness(tag.getFloat("darkness"));
         }
         if (tag.contains("full_light")) {
            data.fullLight = clampFullLight(tag.getFloat("full_light"));
         }
         return data;
      }

      @Override
      public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
         tag.putFloat("darkness", this.darkness);
         tag.putFloat("full_light", this.fullLight);
         return tag;
      }
   }

   private static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath(RealisticNightVision.MODID, path);
   }

   private record Sync(float darkness, float fullLight) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<Sync> TYPE = new CustomPacketPayload.Type<>(id("world_darkness"));
      static final StreamCodec<FriendlyByteBuf, Sync> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> buffer.writeFloat(packet.darkness).writeFloat(packet.fullLight),
         buffer -> new Sync(buffer.readFloat(), buffer.readFloat())
      );

      @Override
      public CustomPacketPayload.Type<Sync> type() {
         return TYPE;
      }
   }

   private record Change(float darkness, float fullLight) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<Change> TYPE = new CustomPacketPayload.Type<>(id("change_world_darkness"));
      static final StreamCodec<FriendlyByteBuf, Change> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> buffer.writeFloat(packet.darkness).writeFloat(packet.fullLight),
         buffer -> new Change(buffer.readFloat(), buffer.readFloat())
      );

      @Override
      public CustomPacketPayload.Type<Change> type() {
         return TYPE;
      }
   }
}
