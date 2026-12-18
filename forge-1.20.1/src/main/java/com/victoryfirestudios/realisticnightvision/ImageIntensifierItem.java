package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.level.Level;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Image intensifier tube; its phosphor decides the colour of the image where it is fitted in a goggle housing. */
public class ImageIntensifierItem extends Item {
   private final NightVisionGoggleType.Phosphor phosphor;

   public ImageIntensifierItem(NightVisionGoggleType.Phosphor phosphor, Properties properties) {
      super(properties);
      this.phosphor = phosphor;
   }

   public NightVisionGoggleType.Phosphor phosphor() {
      return this.phosphor;
   }

   @Override
   public Component getName(ItemStack stack) {
      return PhosphorLabel.withTag("item.realisticnightvision.image_intensifier", this.phosphor);
   }

   /** Burnt-in blemishes stay with the tube. */
   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      super.appendHoverText(stack, context, tooltip, flag);
      TubeSpecs specs = TubeSpecs.of(stack);
      Component grade = specs.grade() >= 0
         ? Component.translatable(TubeGrade.byIndex(specs.grade()).translationKey())
         : Component.translatable("tube_grade.realisticnightvision.standard");
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.grade", grade).withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.fom", specs.fom()).withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.resolution", specs.resolution()).withStyle(ChatFormatting.DARK_GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.snr", String.format(java.util.Locale.ROOT, "%.1f", specs.snr())).withStyle(ChatFormatting.DARK_GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.gain", String.format(java.util.Locale.ROOT, "%,d", specs.gain())).withStyle(ChatFormatting.DARK_GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.tube.halo", String.format(java.util.Locale.ROOT, "%.2f", specs.halo())).withStyle(ChatFormatting.DARK_GRAY));
      int blemishes = Blemishes.count(stack);
      if (blemishes > 0) {
         tooltip.add(Component.translatable("tooltip.realisticnightvision.blemished", blemishes).withStyle(ChatFormatting.DARK_GRAY));
      }
   }
}
