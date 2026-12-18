package com.victoryfirestudios.realisticnightvision;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.io.IOException;
import java.util.Locale;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

public final class NightVisionTuningCommands {
   public static final String ROOT = "rnvui";
   private static final float NUDGE_STEP = 1.0F;
   private static final DynamicCommandExceptionType INVALID_VALUE = new DynamicCommandExceptionType(message -> Component.literal(String.valueOf(message)));
   private static final DynamicCommandExceptionType UNKNOWN_PROFILE = new DynamicCommandExceptionType(
      profile -> Component.literal("Unknown RNV UI profile: " + profile)
   );
   private static final SimpleCommandExceptionType SAVE_FAILED = new SimpleCommandExceptionType(Component.literal("Failed to save RNV UI tuning"));
   private static final SimpleCommandExceptionType LOAD_FAILED = new SimpleCommandExceptionType(Component.literal("Failed to load RNV UI tuning"));
   private static final SuggestionProvider<?> PROFILE_SUGGESTIONS = (context, builder) -> {
      for (NightVisionTuningProfile profile : NightVisionTuningProfile.values()) {
         builder.suggest(profile.id());
      }

      return builder.buildFuture();
   };

   private NightVisionTuningCommands() {
   }

   public static <S> void register(
      CommandDispatcher<S> dispatcher, NightVisionTuning tuning, NightVisionTuningCommands.Feedback<S> feedback, Supplier<String> refresh
   ) {
      register(dispatcher, tuning, null, feedback, refresh, () -> {});
   }

   public static <S> void register(
      CommandDispatcher<S> dispatcher,
      NightVisionTuning tuning,
      @Nullable NightVisionTuningStore store,
      NightVisionTuningCommands.Feedback<S> feedback,
      Supplier<String> refresh,
      Runnable onChanged
   ) {
      register(dispatcher, tuning, store, feedback, refresh, onChanged, () -> "debug unavailable");
   }

   public static <S> void register(
      CommandDispatcher<S> dispatcher,
      NightVisionTuning tuning,
      @Nullable NightVisionTuningStore store,
      NightVisionTuningCommands.Feedback<S> feedback,
      Supplier<String> refresh,
      Runnable onChanged,
      Supplier<String> debug
   ) {
      LiteralArgumentBuilder<S> root = lit("rnvui");
      LiteralArgumentBuilder<S> get = lit("get");
      get.executes(context -> get(context.getSource(), tuning, null, feedback));
      get.then(NightVisionTuningCommands.<S>profileArgument().executes(context -> get(context.getSource(), tuning, profile(context, "profile"), feedback)));
      root.then(get);
      root.then(tuningBranch(NightVisionTuning.Target.OVERLAY, tuning, feedback, onChanged, null));
      root.then(tuningBranch(NightVisionTuning.Target.SHADER, tuning, feedback, onChanged, null));
      RequiredArgumentBuilder<S, String> profileArg = profileArgument();
      profileArg.then(tuningBranch(NightVisionTuning.Target.OVERLAY, tuning, feedback, onChanged, "profile"));
      profileArg.then(tuningBranch(NightVisionTuning.Target.SHADER, tuning, feedback, onChanged, "profile"));
      LiteralArgumentBuilder<S> profileLit = lit("profile");
      profileLit.then(profileArg);
      root.then(profileLit);
      root.then(nudgeBranch(NightVisionTuning.Target.OVERLAY, tuning, feedback, onChanged));
      root.then(nudgeBranch(NightVisionTuning.Target.SHADER, tuning, feedback, onChanged));
      LiteralArgumentBuilder<S> reset = lit("reset");
      reset.executes(context -> reset(context.getSource(), tuning, store, null, feedback, onChanged));
      reset.then(NightVisionTuningCommands.<S>profileArgument().executes(context -> reset(context.getSource(), tuning, store, profile(context, "profile"), feedback, onChanged)));
      root.then(reset);
      root.then(NightVisionTuningCommands.<S>lit("save").executes(context -> save(context.getSource(), tuning, store, feedback)));
      root.then(NightVisionTuningCommands.<S>lit("load").executes(context -> load(context.getSource(), tuning, store, feedback, onChanged)));
      root.then(NightVisionTuningCommands.<S>lit("refresh").executes(context -> refresh(context.getSource(), refresh, feedback)));
      root.then(NightVisionTuningCommands.<S>lit("reload").executes(context -> refresh(context.getSource(), refresh, feedback)));
      root.then(NightVisionTuningCommands.<S>lit("debug").executes(context -> debug(context.getSource(), debug, feedback)));
      dispatcher.register(root);
   }

   private static <S> LiteralArgumentBuilder<S> tuningBranch(
      NightVisionTuning.Target target,
      NightVisionTuning tuning,
      NightVisionTuningCommands.Feedback<S> feedback,
      Runnable onChanged,
      @Nullable String profileArgumentName
   ) {
      LiteralArgumentBuilder<S> builder = lit(target.id());

      for (NightVisionTuning.Axis axis : NightVisionTuning.Axis.values()) {
         LiteralArgumentBuilder<S> axisNode = lit(axis.id());
         LiteralArgumentBuilder<S> add = lit("add");
         add.then(NightVisionTuningCommands.<S>doubleArgument("delta").executes(context -> addValue(
            context.getSource(), tuning, feedback, onChanged, profileOrNull(context, profileArgumentName), target, axis,
            (float)DoubleArgumentType.getDouble(context, "delta")
         )));
         axisNode.then(add);
         axisNode.then(NightVisionTuningCommands.<S>doubleArgument("value").executes(context -> setValue(
            context.getSource(), tuning, feedback, onChanged, profileOrNull(context, profileArgumentName), target, axis,
            (float)DoubleArgumentType.getDouble(context, "value")
         )));
         builder.then(axisNode);
      }

      return builder;
   }

   @SuppressWarnings("unchecked")
   private static <S> RequiredArgumentBuilder<S, String> profileArgument() {
      SuggestionProvider<S> suggestions = (SuggestionProvider<S>)PROFILE_SUGGESTIONS;
      RequiredArgumentBuilder<S, String> argument = RequiredArgumentBuilder.argument("profile", StringArgumentType.word());
      return argument.suggests(suggestions);
   }

   private static <S> LiteralArgumentBuilder<S> nudgeBranch(
      NightVisionTuning.Target target, NightVisionTuning tuning, NightVisionTuningCommands.Feedback<S> feedback, Runnable onChanged
   ) {
      LiteralArgumentBuilder<S> targetNode = lit(target.id());
      targetNode.then(NightVisionTuningCommands.<S>lit("up").executes(context -> addValue(context.getSource(), tuning, feedback, onChanged, null, target, NightVisionTuning.Axis.Y, -1.0F)));
      targetNode.then(NightVisionTuningCommands.<S>lit("down").executes(context -> addValue(context.getSource(), tuning, feedback, onChanged, null, target, NightVisionTuning.Axis.Y, 1.0F)));
      targetNode.then(NightVisionTuningCommands.<S>lit("left").executes(context -> addValue(context.getSource(), tuning, feedback, onChanged, null, target, NightVisionTuning.Axis.X, -1.0F)));
      targetNode.then(NightVisionTuningCommands.<S>lit("right").executes(context -> addValue(context.getSource(), tuning, feedback, onChanged, null, target, NightVisionTuning.Axis.X, 1.0F)));
      LiteralArgumentBuilder<S> nudge = lit("nudge");
      nudge.then(targetNode);
      return nudge;
   }

   private static <S> LiteralArgumentBuilder<S> lit(String name) {
      return LiteralArgumentBuilder.literal(name);
   }

   private static <S> RequiredArgumentBuilder<S, Double> doubleArgument(String name) {
      return RequiredArgumentBuilder.argument(name, DoubleArgumentType.doubleArg());
   }

   private static <S> NightVisionTuningProfile profile(CommandContext<S> context, String name) throws CommandSyntaxException {
      String id = StringArgumentType.getString(context, name).toLowerCase(Locale.ROOT);
      NightVisionTuningProfile profile = NightVisionTuningProfile.byId(id);
      if (profile == null) {
         throw UNKNOWN_PROFILE.create(id);
      } else {
         return profile;
      }
   }

   @Nullable
   private static <S> NightVisionTuningProfile profileOrNull(CommandContext<S> context, @Nullable String name) throws CommandSyntaxException {
      return name != null ? profile(context, name) : null;
   }

   private static <S> int setValue(
      S source,
      NightVisionTuning tuning,
      NightVisionTuningCommands.Feedback<S> feedback,
      Runnable onChanged,
      @Nullable NightVisionTuningProfile profile,
      NightVisionTuning.Target target,
      NightVisionTuning.Axis axis,
      float value
   ) throws CommandSyntaxException {
      try {
         float newValue = profile != null ? tuning.setProfile(profile, target, axis, value) : tuning.setGlobal(target, axis, value);
         onChanged.run();
         feedback.send(source, changedMessage(profile, target, axis, newValue));
         return 1;
      } catch (IllegalArgumentException var9) {
         throw INVALID_VALUE.create(var9.getMessage());
      }
   }

   private static <S> int addValue(
      S source,
      NightVisionTuning tuning,
      NightVisionTuningCommands.Feedback<S> feedback,
      Runnable onChanged,
      @Nullable NightVisionTuningProfile profile,
      NightVisionTuning.Target target,
      NightVisionTuning.Axis axis,
      float delta
   ) throws CommandSyntaxException {
      try {
         float newValue = profile != null ? tuning.addProfile(profile, target, axis, delta) : tuning.addGlobal(target, axis, delta);
         onChanged.run();
         feedback.send(source, changedMessage(profile, target, axis, newValue));
         return 1;
      } catch (IllegalArgumentException var9) {
         throw INVALID_VALUE.create(var9.getMessage());
      }
   }

   private static <S> int get(S source, NightVisionTuning tuning, @Nullable NightVisionTuningProfile profile, NightVisionTuningCommands.Feedback<S> feedback) {
      if (profile == null) {
         feedback.send(source, "RNV UI global " + describe(tuning.globalValues()));
      } else {
         feedback.send(
            source,
            "RNV UI "
               + profile.displayName()
               + " global "
               + describe(tuning.globalValues())
               + "; override "
               + tuning.describeProfileOverride(profile)
               + "; effective "
               + describe(tuning.effectiveValues(profile))
         );
      }

      return 1;
   }

   private static <S> int reset(
      S source,
      NightVisionTuning tuning,
      @Nullable NightVisionTuningStore store,
      @Nullable NightVisionTuningProfile profile,
      NightVisionTuningCommands.Feedback<S> feedback,
      Runnable onChanged
   ) throws CommandSyntaxException {
      if (profile == null) {
         tuning.resetGlobal();
         feedback.send(source, "RNV UI reset global and profile overrides to defaults");
      } else {
         tuning.resetProfile(profile);
         feedback.send(source, "RNV UI reset " + profile.displayName() + " overrides; global fallback applies");
      }

      if (store != null) {
         try {
            store.save(tuning);
         } catch (IOException var7) {
            RealisticNightVision.LOGGER.warn("Failed to persist reset RNV UI tuning", var7);
            throw SAVE_FAILED.create();
         }
      }

      onChanged.run();
      return 1;
   }

   private static <S> int save(S source, NightVisionTuning tuning, @Nullable NightVisionTuningStore store, NightVisionTuningCommands.Feedback<S> feedback) throws CommandSyntaxException {
      if (store == null) {
         feedback.send(source, "RNV UI tuning save skipped; no store configured");
         return 1;
      } else {
         try {
            store.save(tuning);
            feedback.send(source, "RNV UI tuning saved to " + store.path());
            return 1;
         } catch (IOException var5) {
            RealisticNightVision.LOGGER.warn("Failed to save RNV UI tuning", var5);
            throw SAVE_FAILED.create();
         }
      }
   }

   private static <S> int load(
      S source, NightVisionTuning tuning, @Nullable NightVisionTuningStore store, NightVisionTuningCommands.Feedback<S> feedback, Runnable onChanged
   ) throws CommandSyntaxException {
      if (store == null) {
         feedback.send(source, "RNV UI tuning load skipped; no store configured");
         return 1;
      } else {
         try {
            tuning.copyFrom(store.load());
            onChanged.run();
            feedback.send(source, "RNV UI tuning loaded from " + store.path());
            return 1;
         } catch (RuntimeException var6) {
            RealisticNightVision.LOGGER.warn("Failed to load RNV UI tuning", var6);
            throw LOAD_FAILED.create();
         }
      }
   }

   private static <S> int refresh(S source, Supplier<String> refresh, NightVisionTuningCommands.Feedback<S> feedback) {
      feedback.send(source, "RNV UI refresh: " + refresh.get());
      return 1;
   }

   private static <S> int debug(S source, Supplier<String> debug, NightVisionTuningCommands.Feedback<S> feedback) {
      feedback.send(source, "RNV UI debug: " + debug.get());
      return 1;
   }

   private static String changedMessage(@Nullable NightVisionTuningProfile profile, NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
      String scope = profile != null ? profile.displayName() + " " : "global ";
      String units = axis == NightVisionTuning.Axis.SCALE
         ? "scale, >1 larger"
         : (target == NightVisionTuning.Target.OVERLAY ? "GUI pixels, +x right, +y down" : "mask texture pixels, +x right, +y down");
      return "RNV UI " + scope + target.id() + " " + axis.id() + " = " + NightVisionTuning.format(value) + " (" + units + ")";
   }

   private static String describe(NightVisionTuning.Values values) {
      return String.format(
         Locale.ROOT,
         "overlay scale/x/y=%s/%s/%s, shader scale/x/y=%s/%s/%s (+x right, +y down)",
         NightVisionTuning.format(values.overlayScale()),
         NightVisionTuning.format(values.overlayOffsetX()),
         NightVisionTuning.format(values.overlayOffsetY()),
         NightVisionTuning.format(values.shaderMaskScale()),
         NightVisionTuning.format(values.shaderMaskOffsetX()),
         NightVisionTuning.format(values.shaderMaskOffsetY())
      );
   }

   @FunctionalInterface
   public interface Feedback<S> {
      void send(S var1, String var2);
   }
}
