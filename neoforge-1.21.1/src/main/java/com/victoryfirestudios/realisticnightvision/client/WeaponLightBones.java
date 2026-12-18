package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.Reader;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * The weapon light on Point Blank guns (GeckoLib, only reached through the Point Blank hook): the M600 attachment's
 * bone. It hangs on the gun's canted point, which sits at the same place on every rifle while their rails end at
 * different lengths, so it is moved forward or back per gun to the front of that gun's rail (from the gun's own model:
 * its grip point, else its suppressor point). And where it is drawn in the hand is noted, so its light comes from
 * there. Kept apart from Flashlight so nothing else needs GeckoLib.
 */
public final class WeaponLightBones {
   /** The M600 model's bone holding the light (vfs_m600.geo.json / fms_m600.geo.json). */
   private static final String BONE = "m600";
   /** The gun the M600 model was built on, where it sits right: its rail's front relative to its canted point. */
   private static final float REFERENCE_FRONT = frontOf(-30.225F, -53.25F) - -3.9F; // HK416 grip / suppressor / canted
   private static final Map<String, Float> SHIFTS = new HashMap<>();
   @Nullable
   private static Field currentStack;
   private static boolean reflectionFailed;
   @Nullable
   private static PoseStack.Pose shiftedPose;
   private static final Matrix4f SHIFTED_MATRIX = new Matrix4f();

   private WeaponLightBones() {
   }

   public static void note(Object renderer, PoseStack poses, GeoBone bone) {
      if (!BONE.equals(bone.getName())) {
         return;
      }
      // Move the light to the front of this gun's rail (once per drawing: both hooked methods may see the bone).
      PoseStack.Pose pose = poses.last();
      // Pose objects are reused from frame to frame: "already moved" means this very pose with the moved matrix.
      if (pose != shiftedPose || !pose.pose().equals(SHIFTED_MATRIX)) {
         float shift = shiftFor(gunName(renderer));
         if (shift != 0.0F) {
            poses.translate(0.0F, 0.0F, shift / 16.0F);
         }
         shiftedPose = pose;
         SHIFTED_MATRIX.set(pose.pose());
      }
      if (!Flashlight.isRenderingHands() && !HeldLights.isOutside()) {
         return;
      }
      List<GeoCube> cubes = bone.getCubes();
      GeoCube lens = null;
      GeoCube body = null;
      for (GeoCube cube : cubes) {
         if (lens == null || cube.size().z < lens.size().z) {
            lens = cube;
         }
         if (body == null || cube.size().z > body.size().z) {
            body = cube;
         }
      }
      if (lens == null || body == null || lens == body) {
         return;
      }
      // Minecraft has the walking bob in the pose, Iris in the model view matrix: only both together are the view.
      Matrix4f matrix = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).mul(poses.last().pose());
      Vector3f drawnLens = matrix.transformPosition(centre(lens));
      Vector3f drawnBody = matrix.transformPosition(centre(body));
      if (!HeldLights.noteGunOutside(drawnLens, drawnBody)) {
         Flashlight.noteLight(drawnLens, drawnBody);
      }
   }

   /** The gun being drawn (Point Blank's renderer is a GeckoLib item renderer, which keeps the stack it draws). */
   @Nullable
   private static String gunName(Object renderer) {
      if (reflectionFailed) {
         return null;
      }
      try {
         if (currentStack == null) {
            for (Class<?> type = renderer.getClass(); type != null && currentStack == null; type = type.getSuperclass()) {
               for (Field field : type.getDeclaredFields()) {
                  if (field.getType() == ItemStack.class && field.getName().equals("currentItemStack")) {
                     field.setAccessible(true);
                     currentStack = field;
                  }
               }
            }
            if (currentStack == null) {
               reflectionFailed = true;
               return null;
            }
         }
         ItemStack stack = (ItemStack)currentStack.get(renderer);
         return stack == null || stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
      } catch (ReflectiveOperationException | RuntimeException e) {
         reflectionFailed = true;
         return null;
      }
   }

   /** How far to move the light along the gun (model pixels, negative = forward) for this gun. */
   private static float shiftFor(@Nullable String gun) {
      if (gun == null) {
         return 0.0F;
      }
      return SHIFTS.computeIfAbsent(gun, WeaponLightBones::measure);
   }

   private static float measure(String gun) {
      try (Reader reader = Minecraft.getInstance().getResourceManager()
         .openAsReader(ResourceLocation.fromNamespaceAndPath("pointblank", "geo/item/" + gun + ".geo.json"))) {
         JsonObject geometry = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
         Float canted = null;
         Float grip = null;
         Float suppressor = null;
         for (JsonElement element : geometry.getAsJsonArray("bones")) {
            JsonObject bone = element.getAsJsonObject();
            if (!bone.has("pivot")) {
               continue;
            }
            float z = bone.getAsJsonArray("pivot").get(2).getAsFloat();
            switch (bone.get("name").getAsString()) {
               case "_cb_canted" -> canted = z;
               case "_cb_grip" -> grip = z;
               case "_cb_suppressor" -> suppressor = z;
               default -> {
               }
            }
         }
         if (canted == null || grip == null && suppressor == null) {
            return 0.0F;
         }
         return frontOf(grip == null ? Float.NaN : grip, suppressor == null ? Float.NaN : suppressor) - canted - REFERENCE_FRONT;
      } catch (Exception e) {
         return 0.0F;
      }
   }

   /** The front of a gun's rail (z, model pixels): at its grip point, else a little behind its suppressor point. */
   private static float frontOf(float grip, float suppressor) {
      return Float.isNaN(grip) ? suppressor + 23.0F : grip;
   }

   private static Vector3f centre(GeoCube cube) {
      Vector3f sum = new Vector3f();
      int count = 0;
      for (GeoQuad quad : cube.quads()) {
         if (quad == null) {
            continue;
         }
         for (GeoVertex vertex : quad.vertices()) {
            sum.add(vertex.position());
            count++;
         }
      }
      return count == 0 ? sum : sum.div(count);
   }
}
