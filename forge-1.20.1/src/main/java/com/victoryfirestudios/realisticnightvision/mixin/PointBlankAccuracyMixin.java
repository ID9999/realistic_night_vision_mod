package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.NightVisionAccess;
import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional Point Blank integration: accuracy bonuses from infrared attachments (attachments in the group
 * {@code ir_laser}, e.g. an IR laser module) only apply while the shooter has night vision, since the beam is
 * invisible otherwise. Does nothing when Point Blank isn't installed.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.feature.AccuracyFeature")
public abstract class PointBlankAccuracyMixin {
   @Unique
   private static final String realisticnightvision$IR_GROUP = "ir_laser";
   @Unique
   private static final ThreadLocal<ItemStack> realisticnightvision$GUN = new ThreadLocal<>();
   @Unique
   private static final Map<Object, Boolean> realisticnightvision$IR_OWNERS = new WeakHashMap<>();

   /** Remember which gun the accuracy is being calculated for. */
   @Inject(method = "getAccuracyModifier(Lnet/minecraft/world/item/ItemStack;)F", at = @At("HEAD"), require = 0, remap = false)
   private static void realisticnightvision$beginGun(ItemStack itemStack, CallbackInfoReturnable<Float> callback) {
      realisticnightvision$GUN.set(itemStack);
   }

   @Inject(method = "getAccuracyModifier(Lnet/minecraft/world/item/ItemStack;)F", at = @At("RETURN"), require = 0, remap = false)
   private static void realisticnightvision$endGun(ItemStack itemStack, CallbackInfoReturnable<Float> callback) {
      realisticnightvision$GUN.remove();
   }

   /** An infrared attachment's bonus counts as x1 unless the person holding the gun sees through night vision. */
   @Inject(method = "getAccuracyModifier()F", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
   private void realisticnightvision$infraredNeedsNightVision(CallbackInfoReturnable<Float> callback) {
      ItemStack gun = realisticnightvision$GUN.get();
      if (gun == null || !realisticnightvision$isInfrared(this)) {
         return;
      }
      Player holder = NightVisionAccess.findHolder(gun);
      boolean active = holder != null && NightVisionAccess.hasNightVision(holder);
      realisticnightvision$logOnce(active, holder);
      if (!active) {
         callback.setReturnValue(1.0F);
      }
   }

   @Unique
   private static boolean realisticnightvision$loggedActive;
   @Unique
   private static boolean realisticnightvision$loggedInactive;

   @Unique
   private static void realisticnightvision$logOnce(boolean active, Player holder) {
      if (active ? realisticnightvision$loggedActive : realisticnightvision$loggedInactive) {
         return;
      }
      if (active) {
         realisticnightvision$loggedActive = true;
      } else {
         realisticnightvision$loggedInactive = true;
      }
      RealisticNightVision.LOGGER.info(
         "[RNV] Infrared accuracy bonus {} for {} ({} side)",
         active ? "applied (night vision on)" : "ignored (no night vision)",
         holder != null ? holder.getName().getString() : "unknown holder",
         holder != null && holder.level().isClientSide() ? "client" : "server"
      );
   }

   @Unique
   private static boolean realisticnightvision$isInfrared(Object feature) {
      try {
         Object owner = feature.getClass().getMethod("getOwner").invoke(feature);
         if (owner == null) {
            return false;
         }
         synchronized (realisticnightvision$IR_OWNERS) {
            Boolean cached = realisticnightvision$IR_OWNERS.get(owner);
            if (cached != null) {
               return cached;
            }
            boolean infrared = false;
            try {
               Method getGroups = owner.getClass().getMethod("getGroups");
               if (getGroups.invoke(owner) instanceof Collection<?> groups) {
                  infrared = groups.contains(realisticnightvision$IR_GROUP);
               }
            } catch (NoSuchMethodException ignored) {
               // Not an attachment (e.g. a gun's own accuracy feature).
            }
            realisticnightvision$IR_OWNERS.put(owner, infrared);
            return infrared;
         }
      } catch (ReflectiveOperationException | RuntimeException e) {
         return false;
      }
   }
}
