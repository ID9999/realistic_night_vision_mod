package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.victoryfirestudios.realisticnightvision.client.ShaderPackCompat;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Optional Point Blank integration, shader packs only: laser beam attachments (group {@code laser_beam}) are drawn
 * fully lit. A laser emits its own light, but Point Blank draws the beam like any lit surface, so a shader pack shades
 * it as dark as its surroundings at night. Only the light value changes - the material stays Point Blank's own, so
 * depth, sorting and the beam's colour are untouched (lighting only scales the colour, so an IR beam keeps its pure
 * IR red for the night vision tubes). Nothing changes without a shader pack, for any other attachment, or when Point
 * Blank isn't installed.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.client.render.layer.AttachmentLayer")
public abstract class PointBlankInfraredGlowMixin {
   @Unique
   private static final String realisticnightvision$LASER_BEAM_GROUP = "laser_beam";
   /** Full block and sky light. */
   @Unique
   private static final int realisticnightvision$FULL_BRIGHT = 0xF000F0;
   @Unique
   private static final Map<Item, Boolean> realisticnightvision$BEAMS = new WeakHashMap<>();
   @Unique
   private static boolean realisticnightvision$logged;

   /** The light is renderAttachment's own (first int) parameter. */
   @ModifyVariable(method = "renderAttachment", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0, remap = false)
   private int realisticnightvision$fullBrightBeam(int packedLight, com.vicmatskiv.pointblank.client.GunClientState state,
      net.minecraft.client.renderer.RenderType renderType, software.bernie.geckolib.core.animatable.GeoAnimatable animatable, String name, ItemStack gun,
      software.bernie.geckolib.cache.object.BakedGeoModel model, software.bernie.geckolib.core.animatable.model.CoreGeoBone bone, ItemStack attachment) {
      if (attachment == null || attachment.isEmpty() || !realisticnightvision$isBeam(attachment.getItem()) || !ShaderPackCompat.isShaderPackInUse()) {
         return packedLight;
      }
      if (!realisticnightvision$logged) {
         realisticnightvision$logged = true;
         RealisticNightVision.LOGGER.info("[RNV] Drawing laser beams fully lit under the shader pack");
      }
      return realisticnightvision$FULL_BRIGHT;
   }

   @Unique
   private static boolean realisticnightvision$isBeam(Item item) {
      return realisticnightvision$BEAMS.computeIfAbsent(item, i -> {
         try {
            Method getGroups = i.getClass().getMethod("getGroups");
            return getGroups.invoke(i) instanceof Collection<?> groups && groups.contains(realisticnightvision$LASER_BEAM_GROUP);
         } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
         }
      });
   }
}
