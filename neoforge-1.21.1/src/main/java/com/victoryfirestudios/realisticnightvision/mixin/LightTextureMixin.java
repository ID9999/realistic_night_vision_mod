package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.victoryfirestudios.realisticnightvision.client.EnvironmentalDarkness;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin({LightTexture.class})
public abstract class LightTextureMixin {
   @Shadow(
      remap = false
   )
   @Final
   private Minecraft minecraft;
   @Shadow(
      remap = false
   )
   private boolean updateLightTexture;
   @Unique
   private WeakReference<ClientLevel> realisticnightvision$level = new WeakReference<>(null);
   @Unique
   private boolean realisticnightvision$darken;
   @Unique
   private float realisticnightvision$skyBrightness;
   @Unique
   private boolean realisticnightvision$pixelWriteSeen;
   @Unique
   private boolean realisticnightvision$warned;

   @Inject(
      method = {"updateLightTexture(F)V"},
      at = {@At("HEAD")},
      remap = false,
      require = 1
   )
   private void realisticnightvision$prepareDarkness(float partialTick, CallbackInfo callback) {
      ClientLevel level = this.minecraft.level;
      LocalPlayer player = this.minecraft.player;
      GameRenderer renderer = this.minecraft.gameRenderer;
      // A post effect that brings its own darkness (night vision) replaces this; the weapon light's alone doesn't.
      boolean activePostEffect = renderer.currentEffect() != null && ((GameRendererEffectAccessor)renderer).realisticnightvision$isEffectActive()
         && !renderer.currentEffect().getName().equals("realisticnightvision:shaders/post/flashlight.json");
      boolean visionEffect = EnvironmentalDarkness.hasVisionEffect(player);
      boolean supportedDimension = EnvironmentalDarkness.supportsDimension(level);
      boolean darken = EnvironmentalDarkness.shouldApply(level != null && player != null, supportedDimension, activePostEffect, visionEffect);
      boolean changedLevel = level != this.realisticnightvision$level.get();
      if (darken != this.realisticnightvision$darken || changedLevel) {
         this.updateLightTexture = true;
      }

      if (changedLevel) {
         this.realisticnightvision$level = new WeakReference<>(level);
      }

      this.realisticnightvision$darken = darken;
      this.realisticnightvision$skyBrightness = level != null ? (level.getSkyFlashTime() > 0 ? 1.0F : level.getSkyDarken(partialTick)) : 1.0F;
   }

   @ModifyArgs(
      method = {"updateLightTexture(F)V"},
      at = @At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V",
         remap = false
      ),
      remap = false,
      require = 0
   )
   private void realisticnightvision$darkenLightmap(Args args) {
      this.realisticnightvision$pixelWriteSeen = true;
      args.set(
         2,
         EnvironmentalDarkness.apply(
            (Integer)args.get(2),
            ((Integer)args.get(0)).intValue(),
            ((Integer)args.get(1)).intValue(),
            this.realisticnightvision$skyBrightness,
            this.realisticnightvision$darken
         )
      );
   }

   @Inject(
      method = {"updateLightTexture(F)V"},
      at = {@At("RETURN")},
      remap = false,
      require = 1
   )
   private void realisticnightvision$checkLightmap(CallbackInfo callback) {
      if (this.realisticnightvision$darken && !this.realisticnightvision$pixelWriteSeen && !this.realisticnightvision$warned) {
         this.realisticnightvision$warned = true;
         RealisticNightVision.LOGGER.warn("[RNV] Renderer replaced vanilla lightmap writes; Sunglass Effect unavailable on this rendering path");
      }
   }
}
