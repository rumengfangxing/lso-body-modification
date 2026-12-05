package com.lsobodymod.command;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.registry.ModAttributes;
import com.lsobodymod.registry.ModTags;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * Debug and testing commands under {@code /lsobodymod}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BodyModCommand {
    private static final SuggestionProvider<CommandSourceStack> BODY_PART_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    Arrays.stream(BodyPartEnum.values()).map(p -> p.name().toLowerCase(Locale.ROOT)),
                    builder
            );

    private static final SuggestionProvider<CommandSourceStack> SLOT_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    Arrays.stream(ProstheticSlot.values()).map(ProstheticSlot::getSerializedName),
                    builder
            );

    private static final SuggestionProvider<CommandSourceStack> TRACK_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(List.of("native", "bio", "mech", "amputated"), builder);

    private BodyModCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("lsobodymod")
                .then(Commands.literal("status")
                        .executes(ctx -> executeStatus(ctx.getSource(), null))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> executeStatus(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("starmark")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("part", StringArgumentType.word())
                                .suggests(BODY_PART_SUGGESTIONS)
                                .executes(ctx -> executeStarMark(
                                        ctx.getSource(),
                                        null,
                                        StringArgumentType.getString(ctx, "part")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> executeStarMark(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "target"),
                                                StringArgumentType.getString(ctx, "part"))))))
                .then(Commands.literal("track")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("slot", StringArgumentType.word())
                                .suggests(SLOT_SUGGESTIONS)
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .suggests(TRACK_SUGGESTIONS)
                                        .executes(ctx -> executeTrack(
                                                ctx.getSource(),
                                                null,
                                                StringArgumentType.getString(ctx, "slot"),
                                                StringArgumentType.getString(ctx, "type")))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(ctx -> executeTrack(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"),
                                                        StringArgumentType.getString(ctx, "slot"),
                                                        StringArgumentType.getString(ctx, "type")))))))
                .then(registerFloatSetter("stability", 0.0f, 100.0f, (state, val) -> state.setStability(val)))
                .then(registerFloatSetter("durability", 0.0f, Float.MAX_VALUE, (state, val) -> state.setStructuralDurability(val)))
                .then(registerFloatSetter("energy", 0.0f, Float.MAX_VALUE, (state, val) -> state.setEnergy(val)))
                .then(Commands.literal("purify")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> executePurify(ctx.getSource(), null))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> executePurify(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
        );
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> registerFloatSetter(
            String name,
            float min,
            float max,
            BiConsumer<LimbState, Float> setter
    ) {
        return Commands.literal(name)
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("slot", StringArgumentType.word())
                        .suggests(SLOT_SUGGESTIONS)
                        .then(Commands.argument("value", FloatArgumentType.floatArg(min, max))
                                .executes(ctx -> executeFloatSetter(
                                        ctx.getSource(),
                                        null,
                                        name,
                                        StringArgumentType.getString(ctx, "slot"),
                                        FloatArgumentType.getFloat(ctx, "value"),
                                        setter))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> executeFloatSetter(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "target"),
                                                name,
                                                StringArgumentType.getString(ctx, "slot"),
                                                FloatArgumentType.getFloat(ctx, "value"),
                                                setter)))));
    }

    private static ServerPlayer resolveTargetPlayer(CommandSourceStack source, ServerPlayer explicitTarget) {
        if (explicitTarget != null) {
            return explicitTarget;
        }
        if (source.getEntity() instanceof ServerPlayer self) {
            return self;
        }
        source.sendFailure(Component.literal("Specify a target player or run this command as a player."));
        return null;
    }

    private static int executeStatus(CommandSourceStack source, ServerPlayer explicitTarget) {
        ServerPlayer player = resolveTargetPlayer(source, explicitTarget);
        if (player == null) {
            return 0;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            long gameTime = player.level().getGameTime();
            boolean inCombat = cap.isInCombatLock(gameTime);
            long remainingTicks = Math.max(0L, cap.getCombatLockUntilGameTime() - gameTime);
            source.sendSuccess(() -> Component.literal(String.format(
                    "[LSO BodyMod] StarMarks: %d/%d | CombatLock: %s",
                    cap.getStarMarkedParts().size(),
                    cap.getMaxStarMarks(),
                    inCombat ? String.format("ACTIVE (%d ticks)", remainingTicks) : "OFF"
            )), false);

            float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
            float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
            FluidStack sacFluid = FluidSacHandler.getImplantedFluid(cap);
            String fluidText = sacFluid.isEmpty()
                    ? "empty"
                    : sacFluid.getDisplayName().getString() + " " + sacFluid.getAmount() + "/" + FluidSacHandler.getDynamicMaxMb(player, cap) + "mB";
            source.sendSuccess(() -> Component.literal(String.format(
                    "  Bus: SU=%.1f (upkeep %.1f) | Air=%.1f/%.1f | FE=%d/%d | FuelTicks=%d | Fluid=%s",
                    availSU, upkeepSU,
                    cap.getAirBuffer(), cap.getMaxAirBuffer(),
                    cap.getFeBuffer(), cap.getMaxFeBuffer(),
                    cap.getFuelBurnTicks(),
                    fluidText
            )), false);

            IBiomassBridge bridge = BiomassBridgeRegistry.get();
            double lac = player.getAttributeValue(ModAttributes.LACERATION.get());
            double proj = player.getAttributeValue(ModAttributes.PROJECTION.get());
            double tox = player.getAttributeValue(ModAttributes.TOXICITY.get());
            source.sendSuccess(() -> Component.literal(String.format(
                    "  Bio: Fungified=%s Stage=%d Biomass=%d/%d | Lac=%.1f Proj=%.1f Tox=%.1f",
                    bridge.isFungified(player) ? "YES" : "NO",
                    bridge.getEvolutionStage(player),
                    bridge.getBiomass(player),
                    bridge.getMaxBiomass(player),
                    lac, proj, tox
            )), false);

            for (BodyPartEnum part : BodyPartEnum.values()) {
                source.sendSuccess(() -> Component.literal(formatBodyPartLine(cap, part)), false);
                ProstheticSlot handSlot = handSlotFor(part);
                if (handSlot != null) {
                    source.sendSuccess(() -> Component.literal(formatSlotLine("    " + handSlot.name(), cap.getLimbState(handSlot))), false);
                }
            }
        });
        return 1;
    }

    private static String formatBodyPartLine(IBodyModificationCapability cap, BodyPartEnum part) {
        String star = cap.isStarMarked(part) ? "★" : "-";
        LimbTrackType track = cap.getBodyPartTrack(part);
        ProstheticSlot slot = primarySlotFor(part);
        if (slot == null) {
            return String.format("  %s [%s] track=%s (core)", part.name(), star, track.name());
        }
        return formatSlotLine("  " + part.name() + " [" + star + "]", cap.getLimbState(slot));
    }

    private static String formatSlotLine(String label, LimbState state) {
        return String.format(
                "%s track=%s | stab=%.1f | dur=%.1f/%.1f | energy=%.1f/%.1f",
                label,
                state.getTrackType().name(),
                state.getStability(),
                state.getStructuralDurability(),
                state.getMaxStructuralDurability(),
                state.getEnergy(),
                state.getMaxEnergy()
        );
    }

    private static int executeStarMark(CommandSourceStack source, ServerPlayer explicitTarget, String partName) {
        ServerPlayer player = resolveTargetPlayer(source, explicitTarget);
        if (player == null) {
            return 0;
        }
        BodyPartEnum part = parseBodyPart(partName);
        if (part == null) {
            source.sendFailure(Component.literal("Unknown BodyPartEnum: " + partName));
            return 0;
        }
        final int[] result = {0};
        BodyModificationProvider.get(player).ifPresent(cap -> {
            boolean nextState = !cap.isStarMarked(part);
            if (!cap.setStarMarked(part, nextState)) {
                source.sendFailure(Component.literal(String.format(
                        "Cannot star-mark %s: maxStarMarks (%d) reached.",
                        part.name(), cap.getMaxStarMarks()
                )));
                return;
            }
            source.sendSuccess(() -> Component.literal(String.format(
                    "Star-mark ★ on %s: %s",
                    part.name(), nextState ? "ON" : "OFF"
            )), true);
            result[0] = 1;
        });
        return result[0];
    }

    private static int executeTrack(CommandSourceStack source, ServerPlayer explicitTarget, String slotName, String trackName) {
        ServerPlayer player = resolveTargetPlayer(source, explicitTarget);
        if (player == null) {
            return 0;
        }
        ProstheticSlot slot = ProstheticSlot.byName(slotName);
        if (slot == null) {
            source.sendFailure(Component.literal("Unknown ProstheticSlot: " + slotName));
            return 0;
        }
        LimbTrackType trackType = parseTrackType(trackName);
        if (trackType == null) {
            source.sendFailure(Component.literal("Unknown track type: " + trackName + " (expected native|bio|mech|amputated)"));
            return 0;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            LimbState state = cap.getLimbState(slot);
            if (trackType == LimbTrackType.NATIVE_FLESH) {
                state.resetToNative();
            } else if (trackType == LimbTrackType.AMPUTATED) {
                state.setAmputated(true);
            } else {
                state.setTrackType(trackType);
                if (trackType == LimbTrackType.MECH_PROSTHETIC) {
                    if (state.getMaxStructuralDurability() <= 0.0f) {
                        state.setMaxStructuralDurability(100.0f);
                    }
                    if (state.getStructuralDurability() <= 0.0f) {
                        state.setStructuralDurability(state.getMaxStructuralDurability());
                    }
                    if (state.getMaxEnergy() <= 0.0f) {
                        state.setMaxEnergy(100.0f);
                    }
                }
            }
            cap.markDirty();
            source.sendSuccess(() -> Component.literal(String.format(
                    "Set %s track to %s",
                    slot.name(), trackType.name()
            )), true);
        });
        return 1;
    }

    private static int executeFloatSetter(
            CommandSourceStack source,
            ServerPlayer explicitTarget,
            String fieldName,
            String slotName,
            float value,
            BiConsumer<LimbState, Float> setter
    ) {
        ServerPlayer player = resolveTargetPlayer(source, explicitTarget);
        if (player == null) {
            return 0;
        }
        ProstheticSlot slot = ProstheticSlot.byName(slotName);
        if (slot == null) {
            source.sendFailure(Component.literal("Unknown ProstheticSlot: " + slotName));
            return 0;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            setter.accept(cap.getLimbState(slot), value);
            cap.markDirty();
            source.sendSuccess(() -> Component.literal(String.format(
                    "Set %s %s to %.2f",
                    slot.name(), fieldName, value
            )), true);
        });
        return 1;
    }

    private static int executePurify(CommandSourceStack source, ServerPlayer explicitTarget) {
        ServerPlayer player = resolveTargetPlayer(source, explicitTarget);
        if (player == null) {
            return 0;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !held.is(ModTags.Items.ORGANS_BIO)) {
            source.sendFailure(Component.literal("Hold a biological organ item in your main hand to purify it."));
            return 0;
        }
        BioOrganItem.setPurified(held, true);
        source.sendSuccess(() -> Component.literal("Purified bio organ: " + held.getHoverName().getString()), true);
        return 1;
    }

    private static BodyPartEnum parseBodyPart(String name) {
        if (name == null) {
            return null;
        }
        for (BodyPartEnum part : BodyPartEnum.values()) {
            if (part.name().equalsIgnoreCase(name)) {
                return part;
            }
        }
        return null;
    }

    private static LimbTrackType parseTrackType(String name) {
        if (name == null) {
            return null;
        }
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "native", "native_flesh" -> LimbTrackType.NATIVE_FLESH;
            case "bio", "bio_prosthetic" -> LimbTrackType.BIO_PROSTHETIC;
            case "mech", "mech_prosthetic" -> LimbTrackType.MECH_PROSTHETIC;
            case "amputated" -> LimbTrackType.AMPUTATED;
            default -> null;
        };
    }

    private static ProstheticSlot primarySlotFor(BodyPartEnum part) {
        return switch (part) {
            case LEFT_ARM -> ProstheticSlot.LEFT_ARM;
            case RIGHT_ARM -> ProstheticSlot.RIGHT_ARM;
            case LEFT_LEG -> ProstheticSlot.LEFT_LEG;
            case RIGHT_LEG -> ProstheticSlot.RIGHT_LEG;
            case LEFT_FOOT -> ProstheticSlot.LEFT_FOOT;
            case RIGHT_FOOT -> ProstheticSlot.RIGHT_FOOT;
            case HEAD, CHEST -> null;
        };
    }

    private static ProstheticSlot handSlotFor(BodyPartEnum part) {
        return switch (part) {
            case LEFT_ARM -> ProstheticSlot.LEFT_HAND;
            case RIGHT_ARM -> ProstheticSlot.RIGHT_HAND;
            default -> null;
        };
    }
}
