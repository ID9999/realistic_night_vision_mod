package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.victoryfirestudios.realisticnightvision.client.ShaderPackCompat;
import com.llamalad7.mixinextras.sugar.Local;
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
import org.spongepowered.asm.mixin.injection.ModifyArg;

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
   private static final String realisticnightvision$RENDER =
      "Lcom/vicmatskiv/pointblank/client/render/RenderPassRenderer;render(Lsoftware/bernie/geckolib/cache/object/BakedGeoModel;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/VertexConsumer;FIIFFFF)V";
   @Unique
   private static final String realisticnightvision$LASER_BEAM_GROUP = "laser_beam";
   /** Full block and sky light. */
   @Unique
   private static final int realisticnightvision$FULL_BRIGHT = 0xF000F0;
   @Unique
   private static final Map<Item, Boolean> realisticnightvision$BEAMS = new WeakHashMap<>();
   @Unique
   private static boolean realisticnightvision$logged;

   @ModifyArg(method = "renderAttachment", at = @At(value = "INVOKE", target = realisticnightvision$RENDER), index = 7, require = 0, remap = false)
   private int realisticnightvision$fullBrightBeam(int packedLight, @Local(argsOnly = true, ordinal = 1) ItemStack attachment) {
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
