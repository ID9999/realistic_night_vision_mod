package com.victoryfirestudios.realisticnightvision.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/**
 * Heat-giving blocks (everything that emits light: torches, lava, fire, campfires, lamps, lit furnaces ...) in the
 * loaded chunks, for the thermal scope. Scanned in the background a few chunks per tick, nearest first, so their heat
 * shows at any distance (block light is only known close to the player). Sections are skipped quickly through their
 * block palette when they contain no light-emitting block.
 */
public final class HeatSources {
   private static final int CHUNKS_PER_TICK = 24;
   /** Packed block position + light emission (0..15) per chunk. */
   private static final Long2ObjectOpenHashMap<long[]> SOURCES = new Long2ObjectOpenHashMap<>();
   private static final List<ChunkPos> QUEUE = new ArrayList<>();
   private static int queueIndex;
   @Nullable
   private static ClientLevel scannedLevel;

   private HeatSources() {
   }

   /** Client tick while a thermal scope is in use: continue the scan. */
   public static void tick(boolean active) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level != scannedLevel) {
         SOURCES.clear();
         GlassBlocks.clear();
         QUEUE.clear();
         queueIndex = 0;
         scannedLevel = level;
      }
      if (!active || level == null || minecraft.player == null) {
         return;
      }
      // Glass and lights close by: kept up to date quickly.
      if (minecraft.player.tickCount % 10 == 0) {
         ChunkPos near = minecraft.player.chunkPosition();
         for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
               scanChunk(level, new ChunkPos(near.x + dx, near.z + dz));
            }
         }
      }
      if (queueIndex >= QUEUE.size()) {
         startCycle(minecraft, level);
      }
      int end = Math.min(QUEUE.size(), queueIndex + CHUNKS_PER_TICK);
      for (; queueIndex < end; queueIndex++) {
         scanChunk(level, QUEUE.get(queueIndex));
      }
   }

   private static int distanceSquared(ChunkPos a, ChunkPos b) {
      int x = a.x - b.x;
      int z = a.z - b.z;
      return x * x + z * z;
   }

   /** Queue every chunk within render distance, nearest first; forget chunks out of range. */
   private static void startCycle(Minecraft minecraft, ClientLevel level) {
      QUEUE.clear();
      queueIndex = 0;
      ChunkPos centre = minecraft.player.chunkPosition();
      int radius = minecraft.options.getEffectiveRenderDistance() + 1;
      for (int dz = -radius; dz <= radius; dz++) {
         for (int dx = -radius; dx <= radius; dx++) {
            QUEUE.add(new ChunkPos(centre.x + dx, centre.z + dz));
         }
      }
      QUEUE.sort((a, b) -> Integer.compare(distanceSquared(a, centre), distanceSquared(b, centre)));
      SOURCES.keySet().removeIf(key -> {
         ChunkPos pos = new ChunkPos(key);
         return Math.max(Math.abs(pos.x - centre.x), Math.abs(pos.z - centre.z)) > radius;
      });
      GlassBlocks.removeFar(centre, radius);
   }

   private static void scanChunk(ClientLevel level, ChunkPos pos) {
      LevelChunk chunk = level.getChunkSource().getChunk(pos.x, pos.z, false);
      if (chunk == null) {
         SOURCES.remove(pos.toLong());
         GlassBlocks.remove(pos.toLong());
         return;
      }
      LongArrayList found = new LongArrayList();
      it.unimi.dsi.fastutil.floats.FloatArrayList glass = new it.unimi.dsi.fastutil.floats.FloatArrayList();
      LevelChunkSection[] sections = chunk.getSections();
      for (int i = 0; i < sections.length; i++) {
         LevelChunkSection section = sections[i];
         if (section == null || section.hasOnlyAir() || !section.maybeHas(state -> state.getLightEmission() > 0 || GlassBlocks.isGlass(state))) {
            continue;
         }
         int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
         for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
               for (int x = 0; x < 16; x++) {
                  BlockState state = section.getBlockState(x, y, z);
                  int emission = state.getLightEmission();
                  if (emission > 0) {
                     found.add(BlockPos.asLong(pos.getMinBlockX() + x, baseY + y, pos.getMinBlockZ() + z));
                     found.add(emission);
                  } else if (GlassBlocks.isGlass(state)) {
                     GlassBlocks.add(glass, level, state, new BlockPos(pos.getMinBlockX() + x, baseY + y, pos.getMinBlockZ() + z), pos);
                  }
               }
            }
         }
      }
      GlassBlocks.put(pos.toLong(), glass);
      if (found.isEmpty()) {
         SOURCES.remove(pos.toLong());
      } else {
         SOURCES.put(pos.toLong(), found.toLongArray());
      }
   }

   /**
    * Up to {@code max} sources as camera-relative block centres (xyz) and strength (w, emission / 15), favouring
    * sources in the viewing direction, then nearer ones. Returns how many were written.
    */
   static int collect(Vec3 camera, Vec3 look, float[] out, int max) {
      int count = 0;
      // Keep the best-scoring sources; a simple insertion into a small sorted buffer is plenty for a few thousand.
      float[] scores = new float[max];
      for (long[] chunkSources : SOURCES.values()) {
         for (int i = 0; i < chunkSources.length; i += 2) {
            long packed = chunkSources[i];
            double dx = BlockPos.getX(packed) + 0.5 - camera.x;
            double dy = BlockPos.getY(packed) + 0.5 - camera.y;
            double dz = BlockPos.getZ(packed) + 0.5 - camera.z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double facing = distance > 0.001 ? (dx * look.x + dy * look.y + dz * look.z) / distance : 1.0;
            if (facing < 0.5 && distance > 6.0) {
               continue; // well outside the scope's view
            }
            float score = (float)(distance * (2.0 - facing));
            int slot = count < max ? count++ : max;
            if (slot == max) {
               if (score >= scores[max - 1]) {
                  continue;
               }
               slot = max - 1;
            }
            // Insert sorted by score (ascending).
            while (slot > 0 && scores[slot - 1] > score) {
               scores[slot] = scores[slot - 1];
               System.arraycopy(out, (slot - 1) * 4, out, slot * 4, 4);
               slot--;
            }
            scores[slot] = score;
            out[slot * 4] = (float)dx;
            out[slot * 4 + 1] = (float)dy;
            out[slot * 4 + 2] = (float)dz;
            out[slot * 4 + 3] = chunkSources[i + 1] / 15.0F;
         }
      }
      return count;
   }
}
