package com.victoryfirestudios.realisticnightvision.port;

import io.netty.handler.codec.DecoderException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** The 1.21 payload registration on top of one Forge channel (optional on both sides, like the original). */
public final class PayloadRegistrar {
   static final PayloadRegistrar INSTANCE = new PayloadRegistrar();
   private static final String VERSION = "1";
   static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
      new ResourceLocation("realisticnightvision", "main"), () -> VERSION,
      NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION)
   );

   public record Context(@Nullable Player player) {
   }

   record Message(Entry<?> entry, CustomPacketPayload payload) {
   }

   record Entry<T extends CustomPacketPayload>(StreamCodec<FriendlyByteBuf, T> codec, boolean toServer, BiConsumer<T, Context> handler) {
      @SuppressWarnings("unchecked")
      void encode(FriendlyByteBuf buffer, CustomPacketPayload payload) {
         this.codec.encode(buffer, (T)payload);
      }

      @SuppressWarnings("unchecked")
      void handle(CustomPacketPayload payload, Context context) {
         this.handler.accept((T)payload, context);
      }
   }

   private final Map<ResourceLocation, Entry<?>> entries = new HashMap<>();

   private PayloadRegistrar() {
   }

   static {
      CHANNEL.registerMessage(0, Message.class, (message, buffer) -> {
         buffer.writeResourceLocation(message.payload.type().id());
         message.entry.encode(buffer, message.payload);
      }, buffer -> {
         ResourceLocation id = buffer.readResourceLocation();
         Entry<?> entry = INSTANCE.entries.get(id);
         if (entry == null) {
            throw new DecoderException("Unknown payload " + id);
         }
         return new Message(entry, entry.codec().decode(buffer));
      }, (message, supplier) -> {
         NetworkEvent.Context context = supplier.get();
         // Only in the direction it was registered for.
         if (context.getDirection().getReceptionSide().isServer() == message.entry.toServer()) {
            context.enqueueWork(() -> message.entry.handle(message.payload, new Context(context.getSender())));
         }
         context.setPacketHandled(true);
      });
   }

   public PayloadRegistrar optional() {
      return this;
   }

   public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type, StreamCodec<FriendlyByteBuf, T> codec, BiConsumer<T, Context> handler) {
      this.entries.put(type.id(), new Entry<>(codec, true, handler));
   }

   public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type, StreamCodec<FriendlyByteBuf, T> codec, BiConsumer<T, Context> handler) {
      this.entries.put(type.id(), new Entry<>(codec, false, handler));
   }

   static Message message(CustomPacketPayload payload) {
      return new Message(INSTANCE.entries.get(payload.type().id()), payload);
   }

   /** Whether the other side has this mod. */
   public static boolean hasChannel(PacketListener listener, CustomPacketPayload.Type<?> type) {
      Connection connection = listener instanceof ServerGamePacketListenerImpl server ? server.connection : ClientConnection.of(listener);
      return connection != null && CHANNEL.isRemotePresent(connection);
   }

   /** Kept apart so a dedicated server never loads client classes. */
   private static final class ClientConnection {
      @Nullable
      static Connection of(PacketListener listener) {
         return listener instanceof net.minecraft.client.multiplayer.ClientPacketListener client ? client.getConnection() : null;
      }
   }
}