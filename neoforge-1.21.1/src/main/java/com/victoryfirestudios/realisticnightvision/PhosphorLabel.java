package com.victoryfirestudios.realisticnightvision;

import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Item names with a coloured phosphor tag, e.g. "PVS-14 Monocular [Green]".
 * The tag shimmers: a soft highlight sweeps across its letters. It is rebuilt each time the name is drawn,
 * which costs a handful of colour calculations - nothing noticeable.
 */
public final class PhosphorLabel {
   /** One highlight sweep across the tag per this many milliseconds. */
   private static final double SWEEP_PERIOD_MS = 1700.0;
   /** Phase offset between neighbouring letters, so the highlight travels left to right. */
   private static final double LETTER_PHASE = 0.55;
   /** Higher = narrower, sharper highlight. */
   private static final double HIGHLIGHT_SHARPNESS = 6.0;

   private PhosphorLabel() {
   }

   public static MutableComponent withTag(String baseTranslationKey, NightVisionGoggleType.Phosphor phosphor) {
      return Component.translatable(baseTranslationKey).append(" ").append(tag(phosphor));
   }

   public static MutableComponent tag(NightVisionGoggleType.Phosphor phosphor) {
      String text = "[" + phosphor.label() + "]";
      double time = (Util.getMillis() % (long)SWEEP_PERIOD_MS) / SWEEP_PERIOD_MS * Math.PI * 2.0;
      MutableComponent tag = Component.empty();
      for (int i = 0; i < text.length(); i++) {
         double wave = 0.5 + 0.5 * Math.sin(time - i * LETTER_PHASE);
         double highlight = Math.pow(wave, HIGHLIGHT_SHARPNESS);
         int color = mix(phosphor.labelColor(), phosphor.labelShineColor(), highlight);
         tag.append(Component.literal(String.valueOf(text.charAt(i))).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color)).withItalic(false)));
      }
      return tag;
   }

   private static int mix(int from, int to, double t) {
      int r = (int)Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
      int g = (int)Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
      int b = (int)Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
      return r << 16 | g << 8 | b;
   }
}
