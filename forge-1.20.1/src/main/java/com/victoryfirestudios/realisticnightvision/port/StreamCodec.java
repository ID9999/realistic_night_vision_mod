package com.victoryfirestudios.realisticnightvision.port;

import java.util.function.Function;

public interface StreamCodec<B, V> {
   interface Encoder<B, V> {
      void encode(B buffer, V value);
   }

   void encode(B buffer, V value);

   V decode(B buffer);

   static <B, V> StreamCodec<B, V> of(Encoder<B, V> encoder, Function<B, V> decoder) {
      return new StreamCodec<>() {
         @Override
         public void encode(B buffer, V value) {
            encoder.encode(buffer, value);
         }

         @Override
         public V decode(B buffer) {
            return decoder.apply(buffer);
         }
      };
   }

   static <B, V> StreamCodec<B, V> unit(V value) {
      return of((buffer, ignored) -> {
      }, buffer -> value);
   }
}