package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.GogglePoseNetwork;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

public final class GoggleClientPoses {
   private static final Map<Integer, GoggleClientPoses.Pose> REMOTE_POSES = new HashMap<>();
   private static ClientLevel currentLevel;
   private static LocalPlayer localPlayer;
   private static GoggleClientPoses.Pose localPose;

   private GoggleClientPoses() {
   }

   public static void updateLocal(LocalPlayer player, boolean deployed) {
      changeLevel((ClientLevel)player.level());
      if (player != localPlayer) {
         localPlayer = player;
         localPose = new GoggleClientPoses.Pose();
      }

      ItemStack equipment = NightVisionGoggleSlot.wornStack(player);
      localPose.update(equipment, NightVisionGoggleType.fromStack(equipment), deployed, true);
   }

   public static void receive(GogglePoseNetwork.Snapshot snapshot) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         changeLevel(level);
         NightVisionGoggleType type = snapshot.goggleType();
         REMOTE_POSES.computeIfAbsent(snapshot.entityId(), ignored -> new GoggleClientPoses.Pose()).update(type, type, snapshot.deployed(), snapshot.animate());
      }
   }

   public static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel() == currentLevel && event.getEntity() instanceof LivingEntity wearer) {
         REMOTE_POSES.remove(wearer.getId());
      }
   }

   public static void onLogout(LoggingOut event) {
      changeLevel(null);
   }

   private static void changeLevel(ClientLevel level) {
      if (level != currentLevel) {
         currentLevel = level;
         localPlayer = null;
         localPose = null;
         REMOTE_POSES.clear();
      }
   }

   static NightVisionGoggleType wornType(LivingEntity player) {
      if (player instanceof LocalPlayer) {
         return NightVisionGoggleType.fromStack(NightVisionGoggleSlot.wornStack(player));
      } else {
         GoggleClientPoses.Pose pose = player.level() == currentLevel ? REMOTE_POSES.get(player.getId()) : null;
         if (pose != null) {
            return pose.type;
         }
         // No pose from the server: remote players only show what's on their head; other entities (NPCs) can also
         // wear goggles in their Curios slot, which Curios syncs to everyone watching.
         ItemStack shown = player instanceof Player ? player.getItemBySlot(EquipmentSlot.HEAD) : NightVisionGoggleSlot.wornStack(player);
         return NightVisionGoggleType.fromStack(shown);
      }
   }

   static float position(LivingEntity player, WornGoggleModels.Rig rig) {
      GoggleClientPoses.Pose pose = player == localPlayer ? localPose : (player.level() == currentLevel ? REMOTE_POSES.get(player.getId()) : null);
      if (pose == null) {
         return 1.0F;
      } else if (!pose.hasRig || player instanceof LocalPlayer && pose.equipment != NightVisionGoggleSlot.wornStack(player)) {
         return pose.deployed ? 1.0F : 0.0F;
      } else {
         return pose.flip.position(Util.getMillis(), rig.motion());
      }
   }

   /**
    * How far the goggles are in their "off" articulation pose (0 = on, 1 = off), moving smoothly over ARTICULATION_MILLIS
    * with eased ends, whatever happens to the item (its own timer, not reset when the stack is replaced by a sync).
    */
   static float articulationOff(LivingEntity player) {
      GoggleClientPoses.Pose pose = player == localPlayer ? localPose : (player.level() == currentLevel ? REMOTE_POSES.get(player.getId()) : null);
      return pose == null ? 0.0F : pose.articulationOff(Util.getMillis());
   }

   private static final float ARTICULATION_MILLIS = 900.0F;

   private static final class Pose {
      private final GoggleFlipState flip = new GoggleFlipState();
      private float off = -1.0F;
      private long offMillis;

      private float articulationOff(long now) {
         float target = this.deployed ? 0.0F : 1.0F;
         if (this.off < 0.0F) {
            this.off = target;
         } else {
            float step = Math.max(0L, now - this.offMillis) / ARTICULATION_MILLIS;
            this.off = this.off < target ? Math.min(target, this.off + step) : Math.max(target, this.off - step);
         }
         this.offMillis = now;
         return this.off * this.off * (3.0F - 2.0F * this.off);
      }
      private Object equipment;
      private NightVisionGoggleType type;
      private boolean deployed;
      private boolean hasRig;

      private void update(Object equipment, NightVisionGoggleType type, boolean deployed, boolean animate) {
         WornGoggleModels.Rig rig = WornGoggleModels.get(type);
         if (rig != null) {
            this.flip.update(equipment, deployed, animate && this.hasRig, Util.getMillis(), rig.motion());
         } else {
            this.flip.clear();
         }

         this.hasRig = rig != null;
         this.equipment = equipment;
         this.type = type;
         this.deployed = deployed;
      }
   }
}
