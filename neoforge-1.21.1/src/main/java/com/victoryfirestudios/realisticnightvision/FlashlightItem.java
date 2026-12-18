package com.victoryfirestudios.realisticnightvision;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A handheld flashlight or IR laser: right-click switches it on or off; it shines while held in either hand. */
public final class FlashlightItem extends Item {
   private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, RealisticNightVision.MODID);
   public static final Supplier<DataComponentType<Boolean>> LIT = COMPONENTS.register(
      "flashlight_lit",
      () -> DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build()
   );

   private final boolean infrared;

   public FlashlightItem(boolean infrared, Item.Properties properties) {
      super(properties);
      this.infrared = infrared;
   }

   /** Switched on, whichever of the two it is. */
   public static boolean isOn(ItemStack stack) {
      return stack.getItem() instanceof FlashlightItem && Boolean.TRUE.equals(stack.get(LIT.get()));
   }

   public static boolean isInfrared(ItemStack stack) {
      return stack.getItem() instanceof FlashlightItem item && item.infrared;
   }

   private static boolean isOn(ItemStack stack, boolean infrared) {
      return isOn(stack) && ((FlashlightItem)stack.getItem()).infrared == infrared;
   }

   private static InteractionHand onHand(LivingEntity holder, boolean infrared) {
      if (isOn(holder.getMainHandItem(), infrared)) {
         return InteractionHand.MAIN_HAND;
      }
      return isOn(holder.getOffhandItem(), infrared) ? InteractionHand.OFF_HAND : null;
   }

   /** The hand holding a switched-on IR laser (main hand first), or null. */
   public static InteractionHand laserHand(LivingEntity holder) {
      return onHand(holder, true);
   }

   /** Switching it on or off does not replay the equip animation. */
   @Override
   public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
      return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
   }

   public static void register(IEventBus modEventBus) {
      COMPONENTS.register(modEventBus);
   }

   /** The hand holding a switched-on flashlight (main hand first), or null. */
   public static InteractionHand litHand(LivingEntity holder) {
      return onHand(holder, false);
   }

   @Override
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      boolean lit = !isOn(stack);
      if (!level.isClientSide) {
         stack.set(LIT.get(), lit);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3F, lit ? 1.6F : 1.3F);
      }
      // Consumed without swinging the arm: the light would swing away with it.
      return InteractionResultHolder.consume(stack);
   }

   @Override
   public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
      tooltip.add(Component.translatable(isOn(stack) ? "tooltip.realisticnightvision.flashlight.on" : "tooltip.realisticnightvision.flashlight.off")
         .withStyle(isOn(stack) ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.flashlight.use").withStyle(ChatFormatting.DARK_GRAY));
      if (this.infrared) {
         tooltip.add(Component.translatable("tooltip.realisticnightvision.ir_laser").withStyle(ChatFormatting.DARK_GRAY));
      }
   }
}
