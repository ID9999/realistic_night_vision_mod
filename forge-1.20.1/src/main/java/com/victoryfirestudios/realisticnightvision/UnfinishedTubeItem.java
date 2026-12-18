package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.level.Level;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A freshly made tube that still has to be calibrated (in the tube calibrator) before it works. */
public class UnfinishedTubeItem extends Item {
   private final NightVisionGoggleType.Phosphor phosphor;

   public UnfinishedTubeItem(NightVisionGoggleType.Phosphor phosphor, Properties properties) {
      super(properties);
      this.phosphor = phosphor;
   }

   public NightVisionGoggleType.Phosphor phosphor() {
      return this.phosphor;
   }

   @Override
   public Component getName(ItemStack stack) {
      return PhosphorLabel.withTag("item.realisticnightvision.unfinished_image_intensifier", this.phosphor);
   }

   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      super.appendHoverText(stack, context, tooltip, flag);
      tooltip.add(Component.translatable("tooltip.realisticnightvision.unfinished").withStyle(ChatFormatting.DARK_GRAY));
   }
}
