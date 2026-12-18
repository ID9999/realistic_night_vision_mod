package com.victoryfirestudios.realisticnightvision;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public class NightVisionGoggleItem extends Item {
   private final NightVisionGoggleType type;

   public NightVisionGoggleItem(NightVisionGoggleType type, Properties properties) {
      super(properties);
      this.type = type;
   }

   @Override
   public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
      consumer.accept(com.victoryfirestudios.realisticnightvision.port.HeldModel.extensions());
   }

   public NightVisionGoggleType type() {
      return this.type;
   }

   /** The model's name; "<model> Housing" while no tube is fitted. */
   @Override
   public Component getName(ItemStack stack) {
      Component model = Component.translatable("item.realisticnightvision." + this.type.id());
      return Tubes.hasAny(stack) || this.type == NightVisionGoggleType.NVG_BRIDGE ? model : Component.translatable("item.realisticnightvision.housing", model);
   }

   /** The bridge: what is mounted on each side. */
   private static void appendBridge(ItemStack bridge, java.util.List<Component> tooltip) {
      for (int side = 0; side < Bridge.SIDES; side++) {
         ItemStack device = Bridge.device(bridge, side);
         Component mounted = Bridge.isDevice(device)
            ? device.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.WHITE)
            : Component.translatable("tooltip.realisticnightvision.bridge.empty").withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
         tooltip.add(Component.translatable(side == 0 ? "tooltip.realisticnightvision.bridge.left" : "tooltip.realisticnightvision.bridge.right")
            .withStyle(net.minecraft.ChatFormatting.GRAY).append(": ").append(mounted));
         if (Bridge.isThermal(device)) {
            tooltip.add(Component.literal("  ").append(Component.translatable(Bridge.blackHot(device)
               ? "tooltip.realisticnightvision.thermal.black_hot" : "tooltip.realisticnightvision.thermal.white_hot"))
               .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
         } else if (ClipOn.hasClipOn(bridge, side)) {
            tooltip.add(Component.literal("  ").append(Component.translatable("tooltip.realisticnightvision.clip_on",
               ClipOn.fitted(bridge, side).getHoverName(), Component.translatable(ClipOn.mode(bridge, side) == ClipOn.MODE_HIGHLIGHT
                  ? "screen.realisticnightvision.clip_on_settings.highlight" : "screen.realisticnightvision.clip_on_settings.outline")))
               .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
         }
      }
   }

   /** Shows the fitted tubes and a fitted clip-on imager (and its mode) without opening the settings. */
   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
      super.appendHoverText(stack, context, tooltip, flag);
      tooltip.add(Component.translatable(this.type.classKey()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
      if (this.type == NightVisionGoggleType.NVG_BRIDGE) {
         appendBridge(stack, tooltip);
         return;
      }
      int tubes = Tubes.slots(this.type);
      if (!Tubes.hasAny(stack)) {
         tooltip.add(Component.translatable("tooltip.realisticnightvision.no_tubes").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
      } else {
         for (int slot = 0; slot < tubes; slot++) {
            ItemStack tube = Tubes.fitted(stack, slot);
            NightVisionGoggleType.Phosphor phosphor = Tubes.phosphor(tube);
            Component fitted = phosphor != null
               ? PhosphorLabel.tag(phosphor).append(Component.translatable("tooltip.realisticnightvision.tube.short_fom", TubeSpecs.of(tube).fom())
                  .withStyle(net.minecraft.ChatFormatting.DARK_GRAY))
               : Component.translatable("tooltip.realisticnightvision.tube.empty").withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
            tooltip.add(Component.translatable(Tubes.slotKey(tubes, slot)).withStyle(net.minecraft.ChatFormatting.GRAY).append(": ").append(fitted));
         }
      }
      if (this.type.isFusion()) {
         Component mode = Component.translatable(ClipOn.mode(stack, 0) == ClipOn.MODE_HIGHLIGHT
            ? "screen.realisticnightvision.clip_on_settings.highlight" : "screen.realisticnightvision.clip_on_settings.outline");
         tooltip.add(Component.translatable("screen.realisticnightvision.goggle_settings.fusion").append(": ").append(mode)
            .withStyle(net.minecraft.ChatFormatting.GRAY));
      }
      for (int slot = 0; slot < ClipOn.slots(stack); slot++) {
         ItemStack clipOn = ClipOn.fitted(stack, slot);
         if (ClipOn.isClipOn(clipOn)) {
            Component mode = Component.translatable(ClipOn.mode(stack, slot) == ClipOn.MODE_HIGHLIGHT
               ? "screen.realisticnightvision.clip_on_settings.highlight" : "screen.realisticnightvision.clip_on_settings.outline");
            tooltip.add(Component.translatable("tooltip.realisticnightvision.clip_on", clipOn.getHoverName(), mode)
               .withStyle(net.minecraft.ChatFormatting.GRAY));
         }
      }
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack heldStack = player.getItemInHand(hand);
      ItemStack equippedStack = heldStack.copyWithCount(1);
      if (CuriosCompat.isLoaded() && CuriosCompat.hasSlot(player)) {
         // Curios installed: wear them in the Curios goggle slot.
         ItemStack previous = CuriosCompat.swap(player, equippedStack);
         if (previous.isEmpty()) {
            heldStack.shrink(1);
         } else {
            player.setItemInHand(hand, previous.copy());
         }

         player.playSound((SoundEvent)SoundEvents.ARMOR_EQUIP_IRON, 0.45F, 1.15F);
         player.awardStat(Stats.ITEM_USED.get(this));
         return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
      } else if (player instanceof NightVisionGoggleSlotOwner slotOwner) {
         ItemStack slotStack = slotOwner.realisticnightvision$getGoggleSlotItem();
         slotOwner.realisticnightvision$setGoggleSlotItem(equippedStack);
         if (slotStack.isEmpty()) {
            heldStack.shrink(1);
         } else {
            player.setItemInHand(hand, slotStack.copy());
         }

         player.playSound((SoundEvent)SoundEvents.ARMOR_EQUIP_IRON, 0.45F, 1.15F);
         player.awardStat(Stats.ITEM_USED.get(this));
         return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
      } else {
         ItemStack headStack = player.getItemBySlot(EquipmentSlot.HEAD);
         player.setItemSlot(EquipmentSlot.HEAD, equippedStack);
         if (headStack.isEmpty()) {
            heldStack.shrink(1);
         } else {
            player.setItemInHand(hand, headStack.copy());
         }

         player.playSound((SoundEvent)SoundEvents.ARMOR_EQUIP_IRON, 0.45F, 1.15F);
         player.awardStat(Stats.ITEM_USED.get(this));
         return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
      }
   }
}
