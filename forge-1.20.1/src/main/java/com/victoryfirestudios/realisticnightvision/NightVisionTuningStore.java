package com.victoryfirestudios.realisticnightvision;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class NightVisionTuningStore {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private final Path path;

   public NightVisionTuningStore(Path path) {
      this.path = path;
   }

   public Path path() {
      return this.path;
   }

   public NightVisionTuning load() {
      if (!Files.exists(this.path)) {
         return NightVisionTuning.defaults();
      } else {
         try {
            NightVisionTuning var3;
            try (Reader reader = Files.newBufferedReader(this.path, StandardCharsets.UTF_8)) {
               JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
               var3 = NightVisionTuning.fromJson(root);
            }

            return var3;
         } catch (IOException | RuntimeException var6) {
            RealisticNightVision.LOGGER.warn("Failed to load night vision UI tuning from {}; using defaults", this.path, var6);
            return NightVisionTuning.defaults();
         }
      }
   }

   public void save(NightVisionTuning tuning) throws IOException {
      Path parent = this.path.getParent();
      if (parent != null) {
         Files.createDirectories(parent);
      }

      try (Writer writer = Files.newBufferedWriter(this.path, StandardCharsets.UTF_8)) {
         GSON.toJson(tuning.toJson(), writer);
      }
   }
}
