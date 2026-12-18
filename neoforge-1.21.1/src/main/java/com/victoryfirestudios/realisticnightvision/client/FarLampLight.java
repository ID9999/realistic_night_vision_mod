package com.victoryfirestudios.realisticnightvision.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import javax.annotation.Nullable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.Vec3;

/**
 * Lamp light far around the player (beyond DarknessVolume), so distant lit places aren't blacked out: a coarse grid with
 * the strongest block light of every 4x4x4 blocks. Most of the world has no lamp light, which is skipped section by
 * section, so this stays cheap despite its reach.
 */
final class FarLampLight {
   static final int CELL = 4;
   private static final int CELLS_XZ = 128;
   private static final int CELLS_Y = 64;
   private static final int TILES = 8;
   private static final int SECTION_CELLS = 16 / CELL;
   private static final int SECTIONS_XZ = CELLS_XZ / SECTION_CELLS;
   private static final int SECTIONS_Y = CELLS_Y / SECTION_CELLS;
   /** One layer of sections per tick: the grid is renewed in under a second. */
   private static final int BLACK = 0xFF000000;

   private static DynamicTexture texture;
   private static int nextLayer = -1;
   @Nullable
   private static ClientLevel buildLevel;
   private static SectionPos buildOrigin = SectionPos.of(0, 0, 0);
   @Nullable
   private static ClientLevel uploadedLevel;
   private static SectionPos uploadedOrigin = SectionPos.of(0, 0, 0);

   private FarLampLight() {
   }

   static void tick(ClientLevel level, BlockPos center) {
      if (nextLayer < 0 || buildLevel != level) {
         SectionPos middle = SectionPos.of(center);
         buildOrigin = SectionPos.of(middle.x() - SECTIONS_XZ / 2, middle.y() - SECTIONS_Y / 2, middle.z() - SECTIONS_XZ / 2);
         buildLevel = level;
         nextLayer = 0;
      }
      NativeImage pixels = texture().getPixels();
      buildLayer(level, pixels, nextLayer++);
      if (nextLayer >= SECTIONS_Y) {
         texture().upload();
         uploadedLevel = level;
         uploadedOrigin = buildOrigin;
         nextLayer = -1;
      }
   }

   static void reset() {
      nextLayer = -1;
   }

   private static void buildLayer(ClientLevel level, NativeImage pixels, int layer) {
      for (int row = 0; row < SECTION_CELLS; row++) {
         int slice = layer * SECTION_CELLS + row;
         pixels.fillRect((slice % TILES) * CELLS_XZ, (slice / TILES) * CELLS_XZ, CELLS_XZ, CELLS_XZ, BLACK);
      }
      LayerLightEventListener light = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
      for (int sz = 0; sz < SECTIONS_XZ; sz++) {
         for (int sx = 0; sx < SECTIONS_XZ; sx++) {
            DataLayer data = light.getDataLayerData(SectionPos.of(buildOrigin.x() + sx, buildOrigin.y() + layer, buildOrigin.z() + sz));
            if (data != null && !data.isDefinitelyFilledWith(0)) {
               buildSection(data, pixels, sx * SECTION_CELLS, layer * SECTION_CELLS, sz * SECTION_CELLS);
            }
         }
      }
   }

   private static void buildSection(DataLayer data, NativeImage pixels, int cellX, int cellY, int cellZ) {
      for (int cy = 0; cy < SECTION_CELLS; cy++) {
         int slice = cellY + cy;
         int tileX = (slice % TILES) * CELLS_XZ;
         int tileY = (slice / TILES) * CELLS_XZ;
         for (int cz = 0; cz < SECTION_CELLS; cz++) {
            for (int cx = 0; cx < SECTION_CELLS; cx++) {
               int strongest = 0;
               for (int i = 0; i < CELL * CELL * CELL; i++) {
                  strongest = Math.max(strongest, data.get(cx * CELL + (i & 3), cy * CELL + (i >> 4), cz * CELL + (i >> 2 & 3)));
               }
               if (strongest > 0) {
                  pixels.setPixelRGBA(tileX + cellX + cx, tileY + cellZ + cz, BLACK | strongest * 17);
               }
            }
         }
      }
   }

   static boolean ready(@Nullable ClientLevel level) {
      return level != null && level == uploadedLevel;
   }

   static int textureId() {
      return texture().getId();
   }

   /** The camera's position in the grid, in cells. */
   static Vec3 cameraCell(Vec3 camera) {
      return new Vec3((camera.x - uploadedOrigin.minBlockX()) / CELL, (camera.y - uploadedOrigin.minBlockY()) / CELL,
         (camera.z - uploadedOrigin.minBlockZ()) / CELL);
   }

   private static DynamicTexture texture() {
      if (texture == null) {
         RenderSystem.assertOnRenderThread();
         texture = new DynamicTexture(CELLS_XZ * TILES, CELLS_XZ * (CELLS_Y / TILES), true);
         texture.setFilter(false, false);
      }
      return texture;
   }
}