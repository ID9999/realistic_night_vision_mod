package com.victoryfirestudios.realisticnightvision.port;

import java.util.function.Consumer;

public final class RegisterPayloadHandlersEvent {
   private static final RegisterPayloadHandlersEvent INSTANCE = new RegisterPayloadHandlersEvent();

   private RegisterPayloadHandlersEvent() {
   }

   public static void now(Consumer<RegisterPayloadHandlersEvent> listener) {
      listener.accept(INSTANCE);
   }

   public PayloadRegistrar registrar(String version) {
      return PayloadRegistrar.INSTANCE;
   }
}