package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Evaluates leg/arm functional mobility tiers and enforces limping, forced crawling,
 * movement speed penalties, and jump restrictions.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LimbMobilityHandler {
    public enum MobilityTier {
        FULL(0.0),
        ONE_LEG_LIMP(-0.45),
        CRAWL_TWO_ARMS(-0.60),
        CRAWL_ONE_ARM(-0.80),
        IMMOBILE_WIGGLE(-0.95);

        private final double speedPenalty;

        MobilityTier(double speedPenalty) {
            this.speedPenalty = speedPenalty;
        }

        public double getSpeedPenalty() {
            return speedPenalty;
        }
    }

    private static final UUID MOBILITY_SPEED_UUID = UUID.fromString("9e7d4b3c-1f2a-4c6e-8a3b-5d7e9f1a2b3c");
    private static final String MOBILITY_SPEED_NAME = "lsobodymod.mobility_penalty";
    public static final String TAG_FORCED_CRAWL = "lsobodymod_forced_crawl";

    private LimbMobilityHandler() {
    }

    public static MobilityTier getMobilityTier(Player player) {
        if (player == null) {
            return MobilityTier.FULL;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return MobilityTier.FULL;
        }

        int functionalLegs = 0;
        if (isSideFunctional(cap, ProstheticSlot.LEFT_LEG, ProstheticSlot.LEFT_FOOT)) {
            functionalLegs++;
        }
        if (isSideFunctional(cap, ProstheticSlot.RIGHT_LEG, ProstheticSlot.RIGHT_FOOT)) {
            functionalLegs++;
        }

        if (functionalLegs >= 2) {
            return MobilityTier.FULL;
        }
        if (functionalLegs == 1) {
            return MobilityTier.ONE_LEG_LIMP;
        }

        int functionalArms = 0;
        if (isSideFunctional(cap, ProstheticSlot.LEFT_ARM, ProstheticSlot.LEFT_HAND)) {
            functionalArms++;
        }
        if (isSideFunctional(cap, ProstheticSlot.RIGHT_ARM, ProstheticSlot.RIGHT_HAND)) {
            functionalArms++;
        }

        return switch (functionalArms) {
            case 2 -> MobilityTier.CRAWL_TWO_ARMS;
            case 1 -> MobilityTier.CRAWL_ONE_ARM;
            default -> MobilityTier.IMMOBILE_WIGGLE;
        };
    }

    public static boolean mustCrawl(Player player) {
        if (player == null) {
            return false;
        }
        MobilityTier tier = getMobilityTier(player);
        boolean isCrawlTier = tier == MobilityTier.CRAWL_TWO_ARMS
                || tier == MobilityTier.CRAWL_ONE_ARM
                || tier == MobilityTier.IMMOBILE_WIGGLE;
        return isCrawlTier
                && !player.isPassenger()
                && !player.isSleeping()
                && !player.isFallFlying()
                && !player.isInWater();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;
        if (player == null || !player.isAlive()) {
            return;
        }

        MobilityTier tier = getMobilityTier(player);
        if (!player.level().isClientSide()) {
            syncSpeedModifier(player, tier);
        }

        if (tier != MobilityTier.FULL) {
            player.setSprinting(false);
        }

        CompoundTag data = player.getPersistentData();
        if (mustCrawl(player)) {
            player.setForcedPose(Pose.SWIMMING);
            player.setPose(Pose.SWIMMING);
            data.putBoolean(TAG_FORCED_CRAWL, true);
        } else if (data.getBoolean(TAG_FORCED_CRAWL)) {
            player.setForcedPose(null);
            data.remove(TAG_FORCED_CRAWL);
        }
    }

    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (mustCrawl(player)) {
            Vec3 dm = player.getDeltaMovement();
            player.setDeltaMovement(dm.x, Math.min(0.0, dm.y), dm.z);
        } else if (getMobilityTier(player) == MobilityTier.ONE_LEG_LIMP) {
            Vec3 dm = player.getDeltaMovement();
            if (dm.y > 0.0) {
                player.setDeltaMovement(dm.x, dm.y * 0.5, dm.z);
            }
        }
    }

    private static boolean isSideFunctional(IBodyModificationCapability cap,
                                            ProstheticSlot primary,
                                            ProstheticSlot extremity) {
        return isSlotFunctional(cap.getLimbState(primary))
                && isSlotFunctional(cap.getLimbState(extremity));
    }

    private static boolean isSlotFunctional(LimbState state) {
        if (state == null || state.isAmputated()) {
            return false;
        }
        return state.getTrackType() != LimbTrackType.MECH_PROSTHETIC
                || state.getStructuralDurability() > 0.0f;
    }

    private static void syncSpeedModifier(Player player, MobilityTier tier) {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) {
            return;
        }
        AttributeModifier existing = attr.getModifier(MOBILITY_SPEED_UUID);
        double targetPenalty = tier.getSpeedPenalty();
        if (targetPenalty == 0.0) {
            if (existing != null) {
                attr.removeModifier(MOBILITY_SPEED_UUID);
            }
            return;
        }
        if (existing != null && Double.compare(existing.getAmount(), targetPenalty) == 0) {
            return;
        }
        if (existing != null) {
            attr.removeModifier(MOBILITY_SPEED_UUID);
        }
        attr.addTransientModifier(new AttributeModifier(
                MOBILITY_SPEED_UUID,
                MOBILITY_SPEED_NAME,
                targetPenalty,
                AttributeModifier.Operation.MULTIPLY_TOTAL
        ));
    }
}
