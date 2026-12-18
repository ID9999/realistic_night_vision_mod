package com.victoryfirestudios.realisticnightvision;

import com.victoryfirestudios.realisticnightvision.client.GoggleClientPoses;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import com.victoryfirestudios.realisticnightvision.port.StreamCodec;
import com.victoryfirestudios.realisticnightvision.port.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.network.PacketListener;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.Clone;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.StartTracking;
import net.minecraftforge.event.entity.player.PlayerEvent.StopTracking;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent;
import com.victoryfirestudios.realisticnightvision.port.PacketDistributor;
import com.victoryfirestudios.realisticnightvision.port.RegisterPayloadHandlersEvent;
import com.victoryfirestudios.realisticnightvision.port.PayloadRegistrar;

public final class GogglePoseNetwork {
   private static final String PROTOCOL_VERSION = "1";
   /** Server side, per wearer. Players get an entry when tracked; other entities only while they wear goggles. */
   private final Map<LivingEntity, GogglePoseNetwork.WornState> wearers = new IdentityHashMap<>();

   @Nullable
   private static GogglePoseNetwork instance;

   /** Server side: whether this player's goggles are switched on (deployed). Off until told otherwise. */
   public static boolean isDeployed(ServerPlayer player) {
      GogglePoseNetwork tracker = instance;
      GogglePoseNetwork.WornState state = tracker != null ? tracker.wearers.get(player) : null;
      return state != null && state.deployed;
   }

   /**
    * Server side, for non-player wearers (NPCs, mobs): flips their worn goggles down ({@code deployed}) or up, with
    * the flip animation for everyone watching. Cheap to call every so often: it only sends a packet when the
    * goggles or the state actually change, and does nothing for entities without goggles.
    */
   public static void setDeployed(LivingEntity wearer, boolean deployed) {
      GogglePoseNetwork tracker = instance;
      if (tracker != null && !(wearer instanceof Player) && !wearer.level().isClientSide) {
         if (tracker.wearers.containsKey(wearer) || !NightVisionGoggleSlot.wornStack(wearer).isEmpty()) {
            tracker.update(wearer, deployed, true);
         }
      }
   }

   public static void register(IEventBus modEventBus) {
      GogglePoseNetwork tracker = new GogglePoseNetwork();
      instance = tracker;
      RegisterPayloadHandlersEvent.now(event -> {
         PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION).optional();
         registrar.playToServer(GogglePoseNetwork.Toggle.TYPE, GogglePoseNetwork.Toggle.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               tracker.update(sender, packet.deployed, packet.animate);
            }
         });
         registrar.playToClient(
            GogglePoseNetwork.Snapshot.TYPE, GogglePoseNetwork.Snapshot.STREAM_CODEC, (packet, context) -> GoggleClientPoses.receive(packet)
         );
         registrar.playToServer(GogglePoseNetwork.OpenSettings.TYPE, GogglePoseNetwork.OpenSettings.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               GoggleSettingsMenu.open(sender);
            }
         });
         registrar.playToServer(GogglePoseNetwork.SetClipOn.TYPE, GogglePoseNetwork.SetClipOn.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               ItemStack goggles = NightVisionGoggleSlot.wornStack(sender);
               if (NightVisionGoggleSlot.isValidStack(goggles)) {
                  ClipOn.setSettings(goggles, packet.slot, packet.placement, packet.mode);
                  sender.inventoryMenu.broadcastChanges();
               }
            }
         });
         registrar.playToServer(GogglePoseNetwork.SetBlemishes.TYPE, GogglePoseNetwork.SetBlemishes.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               ItemStack goggles = NightVisionGoggleSlot.wornStack(sender);
               // Burnt into the tube in that slot (it keeps them when moved to other goggles).
               if (NightVisionGoggleSlot.isValidStack(goggles) && Tubes.hasTube(goggles, packet.slot)) {
                  ItemStack tube = Tubes.fitted(goggles, packet.slot).copy();
                  Blemishes.set(tube, packet.values);
                  Tubes.fit(goggles, packet.slot, tube);
                  sender.inventoryMenu.broadcastChanges();
               }
            }
         });
         registrar.playToServer(GogglePoseNetwork.SetArticulation.TYPE, GogglePoseNetwork.SetArticulation.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               ItemStack goggles = NightVisionGoggleSlot.wornStack(sender);
               if (GoggleArticulation.isArticulated(goggles)) {
                  GoggleArticulation.set(goggles, packet.values);
                  sender.inventoryMenu.broadcastChanges();
               }
            }
         });
         registrar.playToServer(GogglePoseNetwork.SetOffset.TYPE, GogglePoseNetwork.SetOffset.STREAM_CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
               ItemStack goggles = NightVisionGoggleSlot.wornStack(sender);
               if (NightVisionGoggleSlot.isValidStack(goggles)) {
                  GoggleOffset.set(goggles, packet.forward, packet.up, packet.side);
                  sender.inventoryMenu.broadcastChanges();
               }
            }
         });
      });
      MinecraftForge.EVENT_BUS.register(tracker);
   }

   public static void sendToggle(PacketListener connection, boolean deployed, boolean animate) {
      if (PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.Toggle.TYPE)) {
         PacketDistributor.sendToServer(new GogglePoseNetwork.Toggle(deployed, animate));
      }
   }

   /** Client: open the goggle settings (a server menu, for the clip-on slot). Returns false if the server can't. */
   public static boolean sendOpenSettings(PacketListener connection) {
      if (!PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.OpenSettings.TYPE)) {
         return false;
      }
      PacketDistributor.sendToServer(new GogglePoseNetwork.OpenSettings());
      return true;
   }

   /** Client: store the clip-on's placement on the goggles and its mode. */
   public static void sendClipOn(PacketListener connection, int slot, float[] placement, int mode) {
      if (PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.SetClipOn.TYPE)) {
         PacketDistributor.sendToServer(new GogglePoseNetwork.SetClipOn(slot, placement.clone(), mode));
      }
   }

   /** Client: store the blemishes (burnt-in spots) of one tube of the worn goggles. */
   public static void sendBlemishes(PacketListener connection, int slot, float[] values) {
      if (PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.SetBlemishes.TYPE)) {
         PacketDistributor.sendToServer(new GogglePoseNetwork.SetBlemishes(slot, values));
      }
   }

   /** Client: store the worn goggles' articulation (pods and tilt). */
   public static void sendArticulation(PacketListener connection, float[] values) {
      if (PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.SetArticulation.TYPE)) {
         PacketDistributor.sendToServer(new GogglePoseNetwork.SetArticulation(values.clone()));
      }
   }

   /** Client: store where the worn goggles sit on the head (pixels). */
   public static void sendOffset(PacketListener connection, float forward, float up, float side) {
      if (PayloadRegistrar.hasChannel(connection, GogglePoseNetwork.SetOffset.TYPE)) {
         PacketDistributor.sendToServer(new GogglePoseNetwork.SetOffset(forward, up, side));
      }
   }

   private static boolean canReceive(ServerPlayer player) {
      return player.connection != null && PayloadRegistrar.hasChannel(player.connection, GogglePoseNetwork.Snapshot.TYPE);
   }

   @SubscribeEvent
   public void startTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer observer && canReceive(observer)) {
         if (event.getTarget() instanceof ServerPlayer wearer) {
            GogglePoseNetwork.WornState state = this.state(wearer);
            state.observers.add(observer);
            NightVisionGoggleType type = NightVisionGoggleType.fromStack(NightVisionGoggleSlot.wornStack(wearer));
            if (type != null) {
               PacketDistributor.sendToPlayer(observer, new GogglePoseNetwork.Snapshot(wearer.getId(), type, state.deployed, false));
            }
         } else if (event.getTarget() instanceof LivingEntity wearer) {
            // Non-players: only bother with ones that wear goggles (StartTracking fires for every entity).
            GogglePoseNetwork.WornState state = this.wearers.get(wearer);
            NightVisionGoggleType type = NightVisionGoggleType.fromStack(NightVisionGoggleSlot.wornStack(wearer));
            if (state == null && type == null) {
               return;
            }
            state = this.state(wearer);
            state.observers.add(observer);
            if (type != null) {
               PacketDistributor.sendToPlayer(observer, new GogglePoseNetwork.Snapshot(wearer.getId(), type, state.deployed, false));
            }
         }
      }
   }

   /** Forget non-player wearers that are removed or unloaded (players are handled by logout/clone). */
   @SubscribeEvent
   public void entityLeave(EntityLeaveLevelEvent event) {
      if (!event.getLevel().isClientSide() && !(event.getEntity() instanceof Player) && event.getEntity() instanceof LivingEntity wearer) {
         this.wearers.remove(wearer);
      }
   }

   @SubscribeEvent
   public void stopTracking(StopTracking event) {
      GogglePoseNetwork.WornState state = this.wearers.get(event.getTarget());
      if (state != null) {
         state.observers.remove(event.getEntity());
      }
   }

   @SubscribeEvent
   public void equipmentChanged(TickEvent.PlayerTickEvent event) {
      if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer wearer) {
         GogglePoseNetwork.WornState state = this.wearers.get(wearer);
         if (state != null) {
            this.update(wearer, state.deployed, false);
         }
      }
   }

   @SubscribeEvent
   public void clonePlayer(Clone event) {
      GogglePoseNetwork.WornState original = this.wearers.remove(event.getOriginal());
      if (original != null && event.getEntity() instanceof ServerPlayer wearer) {
         this.state(wearer).deployed = original.deployed;
      }
   }

   @SubscribeEvent
   public void logout(PlayerLoggedOutEvent event) {
      this.wearers.remove(event.getEntity());
   }

   @SubscribeEvent
   public void serverStopped(ServerStoppedEvent event) {
      this.wearers.clear();
   }

   private GogglePoseNetwork.WornState state(LivingEntity wearer) {
      return this.wearers.computeIfAbsent(wearer, ignored -> {
         GogglePoseNetwork.WornState state = new GogglePoseNetwork.WornState();
         // Everyone starts with their goggles up (a player's client says when they are switched on).
         state.deployed = false;
         if (!(wearer instanceof Player) && wearer.level() instanceof ServerLevel level) {
            // Put on after players started watching it: pick up everyone who already sees it.
            for (ServerPlayer observer : level.getChunkSource().chunkMap.getPlayers(wearer.chunkPosition(), false)) {
               if (canReceive(observer)) {
                  state.observers.add(observer);
               }
            }
         }
         return state;
      });
   }

   private void update(LivingEntity wearer, boolean deployed, boolean animate) {
      GogglePoseNetwork.WornState state = this.state(wearer);
      ItemStack equipment = NightVisionGoggleSlot.wornStack(wearer);
      boolean replaced = state.equipment != equipment;
      boolean toggled = state.deployed != deployed;
      if (replaced || toggled) {
         state.equipment = equipment;
         state.deployed = deployed;
         if (replaced || !equipment.isEmpty()) {
            GogglePoseNetwork.Snapshot packet = new GogglePoseNetwork.Snapshot(
               wearer.getId(), NightVisionGoggleType.fromStack(equipment), deployed, animate && !replaced
            );

            for (ServerPlayer observer : state.observers) {
               PacketDistributor.sendToPlayer(observer, packet);
            }
         }
      }
   }

   private static ResourceLocation id(String path) {
      return new ResourceLocation(RealisticNightVision.MODID, path);
   }

   public record Snapshot(int entityId, @Nullable NightVisionGoggleType goggleType, boolean deployed, boolean animate) implements CustomPacketPayload {
      public static final CustomPacketPayload.Type<GogglePoseNetwork.Snapshot> TYPE = new CustomPacketPayload.Type<>(id("worn_pose_snapshot"));
      public static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.Snapshot> STREAM_CODEC = StreamCodec.of((buffer, packet) -> {
         buffer.writeVarInt(packet.entityId);
         buffer.writeNullable(packet.goggleType, (output, type) -> output.writeEnum(type));
         buffer.writeBoolean(packet.deployed).writeBoolean(packet.animate);
      }, buffer -> new GogglePoseNetwork.Snapshot(
         buffer.readVarInt(),
         buffer.readNullable(input -> input.readEnum(NightVisionGoggleType.class)),
         buffer.readBoolean(),
         buffer.readBoolean()
      ));

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.Snapshot> type() {
         return TYPE;
      }
   }

   private record Toggle(boolean deployed, boolean animate) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.Toggle> TYPE = new CustomPacketPayload.Type<>(id("worn_pose_toggle"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.Toggle> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> buffer.writeBoolean(packet.deployed).writeBoolean(packet.animate),
         buffer -> new GogglePoseNetwork.Toggle(buffer.readBoolean(), buffer.readBoolean())
      );

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.Toggle> type() {
         return TYPE;
      }
   }

   private record OpenSettings() implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.OpenSettings> TYPE = new CustomPacketPayload.Type<>(id("open_goggle_settings"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.OpenSettings> STREAM_CODEC = StreamCodec.unit(new GogglePoseNetwork.OpenSettings());

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.OpenSettings> type() {
         return TYPE;
      }
   }

   private record SetArticulation(float[] values) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.SetArticulation> TYPE = new CustomPacketPayload.Type<>(id("goggle_articulation"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.SetArticulation> STREAM_CODEC = StreamCodec.of((buffer, packet) -> {
         for (int i = 0; i < GoggleArticulation.VALUES; i++) {
            buffer.writeFloat(i < packet.values.length ? packet.values[i] : 0.0F);
         }
      }, buffer -> {
         float[] values = new float[GoggleArticulation.VALUES];
         for (int i = 0; i < values.length; i++) {
            values[i] = buffer.readFloat();
         }
         return new GogglePoseNetwork.SetArticulation(values);
      });

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.SetArticulation> type() {
         return TYPE;
      }
   }

   private record SetBlemishes(int slot, float[] values) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.SetBlemishes> TYPE = new CustomPacketPayload.Type<>(id("tube_blemishes"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.SetBlemishes> STREAM_CODEC = StreamCodec.of((buffer, packet) -> {
         buffer.writeVarInt(packet.slot);
         int count = Math.min(packet.values.length, Blemishes.MAX * 3);
         buffer.writeVarInt(count);
         for (int i = 0; i < count; i++) {
            buffer.writeFloat(packet.values[i]);
         }
      }, buffer -> {
         int slot = buffer.readVarInt();
         int count = Math.min(buffer.readVarInt(), Blemishes.MAX * 3);
         float[] values = new float[Math.max(count, 0)];
         for (int i = 0; i < values.length; i++) {
            values[i] = buffer.readFloat();
         }
         return new GogglePoseNetwork.SetBlemishes(Math.max(0, Math.min(slot, Tubes.MAX_SLOTS - 1)), values);
      });

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.SetBlemishes> type() {
         return TYPE;
      }
   }

   private record SetClipOn(int slot, float[] placement, int mode) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.SetClipOn> TYPE = new CustomPacketPayload.Type<>(id("clip_on_settings"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.SetClipOn> STREAM_CODEC = StreamCodec.of((buffer, packet) -> {
         buffer.writeVarInt(packet.slot);
         for (int i = 0; i < ClipOn.PLACEMENT_VALUES; i++) {
            buffer.writeFloat(i < packet.placement.length ? packet.placement[i] : 0.0F);
         }
         buffer.writeVarInt(packet.mode);
      }, buffer -> {
         int slot = buffer.readVarInt();
         float[] placement = new float[ClipOn.PLACEMENT_VALUES];
         for (int i = 0; i < placement.length; i++) {
            placement[i] = buffer.readFloat();
         }
         return new GogglePoseNetwork.SetClipOn(slot, placement, buffer.readVarInt());
      });

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.SetClipOn> type() {
         return TYPE;
      }
   }

   private record SetOffset(float forward, float up, float side) implements CustomPacketPayload {
      static final CustomPacketPayload.Type<GogglePoseNetwork.SetOffset> TYPE = new CustomPacketPayload.Type<>(id("goggle_offset"));
      static final StreamCodec<FriendlyByteBuf, GogglePoseNetwork.SetOffset> STREAM_CODEC = StreamCodec.of(
         (buffer, packet) -> buffer.writeFloat(packet.forward).writeFloat(packet.up).writeFloat(packet.side),
         buffer -> new GogglePoseNetwork.SetOffset(buffer.readFloat(), buffer.readFloat(), buffer.readFloat())
      );

      @Override
      public CustomPacketPayload.Type<GogglePoseNetwork.SetOffset> type() {
         return TYPE;
      }
   }

   private static final class WornState {
      private final Set<ServerPlayer> observers = Collections.newSetFromMap(new IdentityHashMap<>());
      private ItemStack equipment = ItemStack.EMPTY;
      private boolean deployed = true;
   }
}
