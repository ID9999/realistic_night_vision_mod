package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Infrared textures: only visible while night vision is active.
 *
 * Any resource pack (including Point Blank content packs) can list textures in
 * {@code assets/<namespace>/realisticnightvision/ir_textures.json}:
 * <pre>{"textures": ["pointblank:textures/item/fms_laser_cyan.png"]}</pre>
 * Listed textures are made fully transparent on the GPU while night vision is off, and restored while it is on.
 * This applies to every use of the texture: your own gun, other players' guns, items on the ground.
 *
 * To make the beam stand out through the tubes, IR textures should use the IR marker colour: pure red with
 * green = blue = 0 (e.g. 64, 0, 0). The night vision shader renders that colour as a bright IR source.
 */
public final class IrTextures {
   private static final String LIST_DIRECTORY = "realisticnightvision";
   private static final String LIST_FILE = "ir_textures.json";
   /** Textures made crisp (no semi-transparent edge) through night vision, e.g. red dot reticles. */
   private static final String CRISP_LIST_FILE = "crisp_textures.json";
   /** Pixels at least this opaque become fully opaque in the crisp version; the rest are removed. */
   private static final int CRISP_ALPHA_THRESHOLD = 140;
   /** Re-apply periodically in case a texture was reloaded or replaced behind our back. */
   private static final int REAPPLY_INTERVAL_TICKS = 40;

   private static final Map<ResourceLocation, Images> IMAGES = new LinkedHashMap<>();
   @Nullable
   private static Boolean appliedVisible;
   private static boolean dirty;
   private static int ticksSinceApply;

   private IrTextures() {
   }

   public static SimplePreparableReloadListener<Map<ResourceLocation, Images>> listener() {
      return new SimplePreparableReloadListener<>() {
         @Override
         protected Map<ResourceLocation, Images> prepare(ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, NativeImage> infrared = new LinkedHashMap<>();
            Map<ResourceLocation, NativeImage> crisp = new LinkedHashMap<>();
            // Look the lists up directly in every namespace: some packs (e.g. Point Blank's delegating extension
            // pack) don't support listing directories, but always support direct lookups.
            for (String namespace : manager.getNamespaces()) {
               for (Resource resource : manager.getResourceStack(ResourceLocation.fromNamespaceAndPath(namespace, LIST_DIRECTORY + "/" + LIST_FILE))) {
                  readList(manager, resource, infrared);
               }
               for (Resource resource : manager.getResourceStack(ResourceLocation.fromNamespaceAndPath(namespace, LIST_DIRECTORY + "/" + CRISP_LIST_FILE))) {
                  readList(manager, resource, crisp);
               }
            }
            Map<ResourceLocation, Images> images = new LinkedHashMap<>();
            infrared.forEach((texture, image) -> images.put(texture, Images.infrared(image)));
            crisp.forEach((texture, image) -> {
               if (!images.containsKey(texture)) {
                  images.put(texture, Images.crisp(image));
               } else {
                  image.close();
               }
            });
            return images;
         }

         @Override
         protected void apply(Map<ResourceLocation, Images> loaded, ResourceManager manager, ProfilerFiller profiler) {
            IMAGES.values().forEach(Images::close);
            IMAGES.clear();
            IMAGES.putAll(loaded);
            dirty = true;
            if (!IMAGES.isEmpty()) {
               RealisticNightVision.LOGGER.info("[RNV] {} night-vision texture swap(s) registered: {}", IMAGES.size(), IMAGES.keySet());
            }
         }

         @Override
         public String getName() {
            return "realisticnightvision:ir_textures";
         }
      };
   }

   private static void readList(ResourceManager manager, Resource resource, Map<ResourceLocation, NativeImage> loaded) {
      try (Reader reader = resource.openAsReader()) {
         JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
         JsonArray textures = json.getAsJsonArray("textures");
         if (textures == null) {
            return;
         }
         for (JsonElement element : textures) {
            ResourceLocation texture = ResourceLocation.tryParse(element.getAsString());
            if (texture == null || loaded.containsKey(texture)) {
               continue;
            }
            Optional<Resource> textureResource = manager.getResource(texture);
            if (textureResource.isEmpty()) {
               RealisticNightVision.LOGGER.warn("[RNV] Infrared texture {} not found", texture);
               continue;
            }
            try (InputStream input = textureResource.get().open()) {
               loaded.put(texture, NativeImage.read(input));
            }
         }
      } catch (Exception e) {
         RealisticNightVision.LOGGER.warn("[RNV] Could not read infrared texture list from {}", resource.sourcePackId(), e);
      }
   }

   /** Whether a texture is an infrared one that is currently shown (night vision on). */
   public static boolean isShownInfrared(ResourceLocation texture) {
      if (!Boolean.TRUE.equals(appliedVisible)) {
         return false;
      }
      Images images = IMAGES.get(texture);
      return images != null && images.infrared();
   }

   /** Client tick: show IR textures while night vision is active, hide them otherwise. */
   public static void tick(boolean nightVisionActive) {
      if (IMAGES.isEmpty()) {
         return;
      }
      ticksSinceApply++;
      if (!dirty && appliedVisible != null && appliedVisible == nightVisionActive && ticksSinceApply < REAPPLY_INTERVAL_TICKS) {
         return;
      }

      Minecraft minecraft = Minecraft.getInstance();
      IMAGES.forEach((location, images) -> {
         AbstractTexture texture = minecraft.getTextureManager().getTexture(location);
         texture.bind();
         (nightVisionActive ? images.withNightVision : images.withoutNightVision).upload(0, 0, 0, false);
      });
      appliedVisible = nightVisionActive;
      dirty = false;
      ticksSinceApply = 0;
   }

   /** The texture contents to upload while night vision is on, and while it is off. */
   public record Images(NativeImage withNightVision, NativeImage withoutNightVision, boolean infrared) {
      /** Infrared: invisible to the naked eye, unchanged through night vision. */
      static Images infrared(NativeImage original) {
         return new Images(original, new NativeImage(original.format(), original.getWidth(), original.getHeight(), true), true);
      }

      /**
       * Crisp: unchanged to the naked eye; through night vision, semi-transparent pixels are either made fully
       * opaque or removed, so e.g. a red dot reticle loses its fuzzy glow edge (which breaks up into fragments).
       */
      static Images crisp(NativeImage original) {
         NativeImage crisp = new NativeImage(original.format(), original.getWidth(), original.getHeight(), true);
         crisp.copyFrom(original);
         for (int y = 0; y < crisp.getHeight(); y++) {
            for (int x = 0; x < crisp.getWidth(); x++) {
               int abgr = crisp.getPixelRGBA(x, y);
               int alpha = abgr >>> 24;
               crisp.setPixelRGBA(x, y, alpha >= CRISP_ALPHA_THRESHOLD ? abgr | 0xFF000000 : 0);
            }
         }
         return new Images(crisp, original, false);
      }

      void close() {
         this.withNightVision.close();
         this.withoutNightVision.close();
      }
   }
}
