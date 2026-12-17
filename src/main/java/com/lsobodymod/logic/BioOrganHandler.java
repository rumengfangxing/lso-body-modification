package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.api.SlotContext;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.item.BioProstheticItem;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.registry.ModAttributes;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyDamageUtil;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.IBodyDamageCapability;
import sfiomn.legendarysurvivaloverhaul.util.CapabilityUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime handler for the Biological Modification line:
 * <ul>
 *     <li>4 Base Bio Prosthetics + {@code alien_claw_hand} + {@code bionic_interface_node}</li>
 *     <li>11 Bio Organ prototypes with {@link SlotContext} anatomical site differentiation</li>
 *     <li>Custom Forge attributes ({@code laceration}, {@code projection}, {@code toxicity})</li>
 *     <li>Strict {@link BiomassBridgeRegistry#get()} integration &amp; {@link GrowthFormulaHelper} dynamic scaling</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BioOrganHandler {
    private static final String TAG_ACID_GLOB = "lsobodymod_bio_acid_glob";
    private static final String TAG_BONE_NEEDLE = "lsobodymod_bio_bone_needle";
    private static final String TAG_BIO_PROJ_DMG = "lsobodymod_bio_proj_dmg";
    private static final String TAG_BIO_PROJ_TOX = "lsobodymod_bio_proj_tox";
    private static final String TAG_BIO_PROJ_LAC = "lsobodymod_bio_proj_lac";
    private static final String TAG_MARTYR_COOLDOWN = "lsobodymod_martyr_cd";

    private static final UUID BIO_LACERATION_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000001");
    private static final UUID BIO_PROJECTION_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000002");
    private static final UUID BIO_TOXICITY_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000003");
    private static final UUID BIO_ARMOR_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000004");
    private static final UUID BIO_TOUGHNESS_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000005");
    private static final UUID BIO_KB_RES_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000006");
    private static final UUID BIO_MAX_HEALTH_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000007");
    private static final UUID BIO_ATK_SPEED_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000008");
    private static final UUID BIO_MOVE_SPEED_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-000000000009");
    private static final UUID BIO_ENTITY_REACH_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-00000000000a");
    private static final UUID BIO_STEP_HEIGHT_UUID = UUID.fromString("e5f6a7b8-5555-4000-8000-00000000000b");

    private static final ThreadLocal<Boolean> BIO_PROC_GUARD = ThreadLocal.withInitial(() -> false);
    private static final Map<UUID, Integer> CANNON_HIT_COUNTER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SPORE_BURST_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_AGONY_PULSE_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_THORNS_TICK = new ConcurrentHashMap<>();

    private BioOrganHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            UUID id = event.getEntity().getUUID();
            CANNON_HIT_COUNTER.remove(id);
            LAST_SPORE_BURST_TICK.remove(id);
            LAST_AGONY_PULSE_TICK.remove(id);
            LAST_THORNS_TICK.remove(id);
        }
    }

    /**
     * Converts Bio Core efficiency + {@link IBiomassBridge} state into an equivalent
     * normalized SU value ({@code 0..1024}) so every bio formula flows through {@link GrowthFormulaHelper}.
     */
    public static float getBioEquivalentSU(@Nullable Player player, @Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return 0.0f;
        }
        float bioCoreEff = PowerAndCoreLogic.getBioCoreEfficiency(cap);
        float rBio = 0.35f * bioCoreEff;
        if (player != null) {
            IBiomassBridge bridge = BiomassBridgeRegistry.get();
            if (bridge.isFungified(player)) {
                int maxBio = Math.max(1, bridge.getMaxBiomass(player));
                float ratio = Mth.clamp(bridge.getBiomass(player) / (float) maxBio, 0.0f, 1.0f);
                float stage = Mth.clamp(bridge.getEvolutionStage(player) / 5.0f, 0.0f, 1.0f);
                rBio += 0.35f * ratio + 0.30f * stage;
            } else {
                float foodRatio = Mth.clamp(player.getFoodData().getFoodLevel() / 20.0f, 0.0f, 1.0f);
                rBio += 0.15f * foodRatio;
            }
        }
        return Mth.clamp(rBio, 0.0f, 1.0f) * 1024.0f;
    }

    /**
     * Secondary {@code infection_core} mounted in an abdomen slot grants a 30% biomass cost discount.
     */
    public static float getBiomassCostDiscount(@Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return 1.0f;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.isActive() && mount.getOrganStack().is(ModItems.INFECTION_CORE.get())) {
                return 0.70f;
            }
        }
        return 1.0f;
    }

    /**
     * Stability drain multiplier from {@code bionic_interface_node} (0.85x) and abdomen {@code calcified_core} (0.55x).
     */
    public static float getStabilityDrainMultiplier(@Nullable IBodyModificationCapability cap,
                                                    @Nullable OrganMountState organMount) {
        float mult = 1.0f;
        if (organMount != null && organMount.hasInterface()
                && organMount.getInterfaceStack().is(ModItems.BIONIC_INTERFACE_NODE.get())) {
            mult *= 0.85f;
        }
        if (cap != null) {
            for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
                OrganMountState m = cap.getOrganMount(slot);
                if (m.isActive() && m.getOrganStack().is(ModItems.CALCIFIED_CORE.get())) {
                    float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
                    mult *= Math.max(0.45f, 0.65f - 0.20f * gMod);
                    break;
                }
            }
            // Apply external API part stability drain multipliers (e.g. FIB-mod mycelial_shoulder_tendril -25%)
            for (InterfaceSlot slot : InterfaceSlot.values()) {
                OrganMountState m = cap.getOrganMount(slot);
                if (m.isActive() && m.hasOrgan()) {
                    IBodyPartBehavior behavior = BodyModApi.getPartBehavior(m.getOrganStack());
                    if (behavior != null) {
                        float apiMult = behavior.getStabilityDrainMultiplier(cap, m.getOrganStack());
                        if (Float.isFinite(apiMult) && apiMult > 0.0f) {
                            mult *= apiMult;
                        }
                    }
                }
            }
        }
        return Math.max(0.15f, mult);
    }

    /**
     * Abdomen {@code flesh_core} suppresses low-stability tremor/weakness penalties down to 25% (default 40%).
     */
    public static float getRejectionTremorThreshold(@Nullable IBodyModificationCapability cap) {
        if (cap != null) {
            for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
                OrganMountState m = cap.getOrganMount(slot);
                if (m.isActive() && m.getOrganStack().is(ModItems.FLESH_CORE.get())) {
                    return 25.0f;
                }
            }
        }
        return 40.0f;
    }

    /**
     * Abdomen {@code flesh_core} amplifies incoming medical bandage healing dynamically (+25%..+45%).
     */
    public static float getBandageHealMultiplier(@Nullable IBodyModificationCapability cap) {
        if (cap != null) {
            for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
                OrganMountState m = cap.getOrganMount(slot);
                if (m.isActive() && m.getOrganStack().is(ModItems.FLESH_CORE.get())) {
                    float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
                    return 1.25f + 0.20f * gMod;
                }
            }
        }
        return 1.0f;
    }

    public static boolean hasActiveFleshCore(@Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.CHEST, InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState m = cap.getOrganMount(slot);
            if (m.isActive() && m.getOrganStack().is(ModItems.FLESH_CORE.get())) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasActiveAbdomenFungalSac(@Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState m = cap.getOrganMount(slot);
            if (m.isActive() && m.getOrganStack().is(ModItems.FUNGAL_SAC.get())) {
                return true;
            }
        }
        return false;
    }

    public static boolean dealBioProcDamage(ServerPlayer player,
                                            LivingEntity target,
                                            float amount,
                                            boolean armorPiercing) {
        if (player == null || target == null || !target.isAlive() || !Float.isFinite(amount) || amount <= 0.0f) {
            return false;
        }
        if (BIO_PROC_GUARD.get()) {
            return false;
        }
        BIO_PROC_GUARD.set(true);
        try {
            return target.hurt(
                    armorPiercing ? player.damageSources().magic() : player.damageSources().playerAttack(player),
                    amount
            );
        } finally {
            BIO_PROC_GUARD.set(false);
        }
    }

    private static float getSymbioticMultiplier(@Nullable SlotContext ctx) {
        return (ctx != null && ctx.limbTrackType() == LimbTrackType.BIO_PROSTHETIC) ? 1.20f : 1.0f;
    }

    private static boolean consumeBioSkillCost(ServerPlayer player,
                                               IBodyModificationCapability cap,
                                               int baseBiomassCost,
                                               float fallbackExhaustion) {
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        int cost = Math.max(1, Math.round(baseBiomassCost * getBiomassCostDiscount(cap)));
        if (bridge.isFungified(player)) {
            if (bridge.consumeBiomass(player, cost)) {
                return true;
            }
        }
        player.causeFoodExhaustion(fallbackExhaustion);
        return true;
    }

    // --- 20-tick server attribute sync & passive organ ticks ---

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || !player.isAlive() || player.tickCount % 20 != 0) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        float bioSU = getBioEquivalentSU(player, cap);
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        boolean dirty = false;

        double laceration = 0.0;
        double projection = 0.0;
        double toxicity = 0.0;
        double armor = 0.0;
        double toughness = 0.0;
        double kbRes = 0.0;
        double maxHealth = 0.0;
        double atkSpeed = 0.0;
        double moveSpeed = 0.0;
        double entityReach = 0.0;
        double stepHeight = 0.0;

        boolean hasBioLeg = false;
        boolean hasChestInfectionMultiplier = false;
        float chestInfectionBoost = 1.0f;
        boolean hasChestMartyrBoost = false;

        // 1. Base Bio Prosthetics + Alien Claw Hand
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated() || limb.getTrackType() != LimbTrackType.BIO_PROSTHETIC) {
                continue;
            }
            float stab = limb.getStability();
            if (stab < 20.0f) {
                continue;
            }
            float stabMult = Mth.clamp(stab / 100.0f, 0.25f, 1.0f);
            ItemStack stack = limb.getProstheticStack();

            if (stack.getItem() instanceof BioProstheticItem bioLimb) {
                switch (bioLimb.getRole()) {
                    case ARM -> {
                        armor += GrowthFormulaHelper.computeScaledEffect(1.8f, 0.40f, 0.25f, cap, bioSU, 0.0f) * stabMult;
                        laceration += GrowthFormulaHelper.computeScaledEffect(1.2f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                    }
                    case DEXTEROUS_HAND -> {
                        atkSpeed += GrowthFormulaHelper.computeScaledEffect(0.10f, 0.35f, 0.25f, cap, bioSU, 0.0f) * stabMult;
                        projection += GrowthFormulaHelper.computeScaledEffect(1.6f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        toxicity += GrowthFormulaHelper.computeScaledEffect(1.2f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                    }
                    case LEG -> {
                        hasBioLeg = true;
                        moveSpeed += GrowthFormulaHelper.computeScaledEffect(0.018f, 0.35f, 0.25f, cap, bioSU, 0.0f) * stabMult;
                        maxHealth += GrowthFormulaHelper.computeScaledEffect(2.0f, 0.40f, 0.25f, cap, bioSU, 0.0f) * stabMult;
                    }
                    case FOOT -> {
                        if (cap.isBuffToggleActive()) {
                            stepHeight = Math.max(stepHeight, 0.5);
                        }
                    }
                }
            } else if (stack.is(ModItems.ALIEN_CLAW_HAND.get())) {
                laceration += GrowthFormulaHelper.computeScaledEffect(3.2f, 0.55f, 0.40f, cap, bioSU, 0.0f) * stabMult;
                atkSpeed += GrowthFormulaHelper.computeScaledEffect(0.14f, 0.35f, 0.25f, cap, bioSU, 0.0f) * stabMult;
            }

            // Natural biological tissue self-repair when stability >= 60%
            if (stab >= 60.0f && player.tickCount % 100 == 0) {
                BodyDamageUtil.healBodyPart(player, slot.getBodyPart(), 0.25f);
            }
        }

        if (hasBioLeg && player.isSprinting()) {
            FoodData food = player.getFoodData();
            float ex = food.getExhaustionLevel();
            if (ex > 0.2f) {
                food.setExhaustion(ex * 0.80f);
            }
        }

        // 2. Mounted Bio Organs with SlotContext site differentiation
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive()) {
                continue;
            }
            ItemStack organStack = mount.getOrganStack();
            if (!(organStack.getItem() instanceof BioOrganItem bioOrgan)) {
                continue;
            }

            SlotContext ctx = cap.getSlotContext(slot);
            float stabMult = Mth.clamp(mount.getLocalStability() / 100.0f, 0.25f, 1.0f);
            float symMult = getSymbioticMultiplier(ctx);
            float siteMult = stabMult * symMult;

            switch (bioOrgan.getOrganType()) {
                case INFECTION_CORE -> {
                    if (slot.isPrimaryCoreSlot()) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(2.5f, 0.50f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        hasChestInfectionMultiplier = true;
                        chestInfectionBoost = 1.20f + 0.25f * GrowthFormulaHelper.getModDepthFactor(cap);
                        if (player.tickCount % 80 == 0 && bridge.isFungified(player)) {
                            int gain = Math.max(1, Math.round(
                                    GrowthFormulaHelper.computeScaledEffect(1.2f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult));
                            bridge.addBiomass(player, gain);
                        }
                    } else if (slot.isSecondaryCoreSlot()) {
                        projection += GrowthFormulaHelper.computeScaledEffect(2.0f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        if (player.tickCount % 80 == 0) {
                            FoodData food = player.getFoodData();
                            if (food.getSaturationLevel() > 2.0f) {
                                food.setSaturation(Math.max(0.0f, food.getSaturationLevel() - 0.5f));
                                if (bridge.isFungified(player)) {
                                    bridge.addBiomass(player, 1);
                                }
                                if (mount.getLocalStability() < 100.0f) {
                                    mount.setLocalStability(mount.getLocalStability() + 0.6f);
                                    dirty = true;
                                }
                            }
                        }
                    }
                }
                case CALCIFIED_CORE -> {
                    if (slot.isPrimaryCoreSlot()) {
                        armor += GrowthFormulaHelper.computeScaledEffect(5.0f, 0.50f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        toughness += GrowthFormulaHelper.computeScaledEffect(2.5f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        kbRes += Math.min(0.45, GrowthFormulaHelper.computeScaledEffect(0.22f, 0.40f, 0.30f, cap, bioSU, 0.0f) * stabMult);
                    } else if (slot.isSecondaryCoreSlot()) {
                        armor += GrowthFormulaHelper.computeScaledEffect(3.0f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        laceration += GrowthFormulaHelper.computeScaledEffect(2.2f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                    }
                }
                case FLESH_CORE -> {
                    if (slot.isPrimaryCoreSlot()) {
                        maxHealth += GrowthFormulaHelper.computeScaledEffect(5.0f, 0.55f, 0.40f, cap, bioSU, 0.0f) * stabMult;
                        if (player.tickCount % 60 == 0) {
                            float regen = GrowthFormulaHelper.computeScaledEffect(1.0f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                            boolean injured = player.getHealth() < player.getMaxHealth();
                            IBodyDamageCapability lsoCap = CapabilityUtil.getBodyDamageCapability(player);
                            BodyPartEnum worstPart = findMostDamagedNonMechPart(cap, lsoCap);
                            if (injured || worstPart != null) {
                                if (!bridge.isFungified(player) || !bridge.consumeBiomass(player, 1)) {
                                    player.causeFoodExhaustion(0.3f);
                                }
                                if (injured) {
                                    player.heal(regen);
                                }
                                if (worstPart != null) {
                                    BodyDamageUtil.healBodyPart(player, worstPart, regen * 1.25f);
                                }
                            }
                            if (player.tickCount % 80 == 0) {
                                if (restoreGlobalBioStability(cap, 1.0f * stabMult)) {
                                    dirty = true;
                                }
                            }
                        }
                    } else if (slot.isSecondaryCoreSlot()) {
                        maxHealth += GrowthFormulaHelper.computeScaledEffect(3.0f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                    }
                }
                case BONE_CLAW -> {
                    if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(4.2f, 0.50f, 0.35f, cap, bioSU, 0.0f) * siteMult;
                    } else if (slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(2.4f, 0.45f, 0.30f, cap, bioSU, 0.0f) * siteMult;
                        armor += GrowthFormulaHelper.computeScaledEffect(2.2f, 0.40f, 0.25f, cap, bioSU, 0.0f) * siteMult;
                    }
                }
                case HOOK_SCYTHE -> {
                    if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(3.0f, 0.45f, 0.30f, cap, bioSU, 0.0f) * siteMult;
                        projection += GrowthFormulaHelper.computeScaledEffect(2.5f, 0.45f, 0.30f, cap, bioSU, 0.0f) * siteMult;
                        entityReach += Math.min(1.6, GrowthFormulaHelper.computeScaledEffect(0.85f, 0.35f, 0.25f, cap, bioSU, 0.0f) * siteMult);
                    } else if (slot == InterfaceSlot.BACK) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(3.8f, 0.50f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                    }
                }
                case VENOM_GLAND -> {
                    if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(4.5f, 0.50f, 0.40f, cap, bioSU, 0.0f) * siteMult;
                    } else if (slot == InterfaceSlot.EYE) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(2.8f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        projection += GrowthFormulaHelper.computeScaledEffect(2.2f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        if (player.hasEffect(MobEffects.POISON)) {
                            player.removeEffect(MobEffects.POISON);
                        }
                    } else if (slot.isSecondaryCoreSlot()) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(3.2f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        if (player.tickCount % 80 == 0) {
                            boolean cleansed = player.removeEffect(MobEffects.POISON)
                                    | player.removeEffect(MobEffects.WITHER)
                                    | player.removeEffect(MobEffects.HUNGER);
                            if (cleansed) {
                                player.heal(2.0f * stabMult);
                                if (bridge.isFungified(player)) {
                                    bridge.addBiomass(player, 1);
                                }
                            }
                        }
                    }
                }
                case BIOMASS_CANNON -> {
                    if (slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER) {
                        projection += GrowthFormulaHelper.computeScaledEffect(4.8f, 0.50f, 0.40f, cap, bioSU, 0.0f) * siteMult;
                    } else if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        projection += GrowthFormulaHelper.computeScaledEffect(3.8f, 0.50f, 0.35f, cap, bioSU, 0.0f) * siteMult;
                        laceration += GrowthFormulaHelper.computeScaledEffect(1.8f, 0.40f, 0.25f, cap, bioSU, 0.0f) * siteMult;
                    }
                }
                case ABYSSAL_MAW -> {
                    if (slot == InterfaceSlot.CHEST) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(3.6f, 0.50f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                    } else if (slot.isSecondaryCoreSlot()) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(2.2f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        maxHealth += GrowthFormulaHelper.computeScaledEffect(2.5f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        if (player.removeEffect(MobEffects.HUNGER)) {
                            player.getFoodData().eat(2, 0.6f);
                            if (bridge.isFungified(player)) {
                                bridge.addBiomass(player, 1);
                            }
                        }
                    }
                }
                case BROOD_POUCH -> {
                    float maxBrood = Math.max(3.0f, Math.min(8.0f,
                            Math.round(GrowthFormulaHelper.computeScaledCapacity(3.0f, 0.50f, 0.50f, cap, bioSU, 0.0f))));
                    if (Math.abs(mount.getMaxLocalEnergy() - maxBrood) > 0.1f) {
                        mount.setMaxLocalEnergy(maxBrood);
                        dirty = true;
                    }
                    int incubateInterval = PowerAndCoreLogic.hasActiveBioCore(cap) ? 100 : 160;
                    if (player.tickCount % incubateInterval == 0 && mount.getLocalEnergy() < mount.getMaxLocalEnergy()) {
                        mount.setLocalEnergy(mount.getLocalEnergy() + 1.0f);
                        dirty = true;
                    }
                    if (slot.isSecondaryCoreSlot()) {
                        IBodyDamageCapability lsoCap = CapabilityUtil.getBodyDamageCapability(player);
                        BodyPartEnum criticalPart = findCriticallyInjuredNonMechPart(cap, lsoCap, 0.40f);
                        boolean lowHp = player.getHealth() < player.getMaxHealth() * 0.45f;
                        if (mount.getLocalEnergy() >= 1.0f && (lowHp || criticalPart != null)) {
                            mount.setLocalEnergy(mount.getLocalEnergy() - 1.0f);
                            float shield = GrowthFormulaHelper.computeScaledEffect(4.0f, 0.50f, 0.40f, cap, bioSU, 0.0f) * stabMult;
                            player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), Math.min(12.0f, shield)));
                            if (criticalPart != null) {
                                BodyDamageUtil.healBodyPart(player, criticalPart, 3.0f);
                            }
                            mount.setLocalStability(mount.getLocalStability() + 8.0f);
                            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.7f, 1.3f);
                            dirty = true;
                        }
                    } else if (slot == InterfaceSlot.BACK) {
                        projection += GrowthFormulaHelper.computeScaledEffect(2.8f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        toxicity += GrowthFormulaHelper.computeScaledEffect(2.2f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                    }
                }
                case FUNGAL_SAC -> {
                    if (slot == InterfaceSlot.BACK) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(4.2f, 0.50f, 0.40f, cap, bioSU, 0.0f) * stabMult;
                    } else if (slot.isSecondaryCoreSlot()) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(2.8f, 0.45f, 0.30f, cap, bioSU, 0.0f) * stabMult;
                        float maxReserve = GrowthFormulaHelper.computeScaledCapacity(50.0f, 0.50f, 0.50f, cap, bioSU, 0.0f);
                        if (Math.abs(mount.getMaxLocalEnergy() - maxReserve) > 0.5f) {
                            mount.setMaxLocalEnergy(maxReserve);
                            dirty = true;
                        }
                        if (player.tickCount % 40 == 0 && mount.getLocalEnergy() < mount.getMaxLocalEnergy()) {
                            mount.setLocalEnergy(mount.getLocalEnergy() + 2.0f * stabMult);
                            dirty = true;
                        }
                        if (bridge.isFungified(player) && mount.getLocalEnergy() >= 10.0f) {
                            int maxBio = bridge.getMaxBiomass(player);
                            if (maxBio > 0 && bridge.getBiomass(player) < maxBio / 2) {
                                mount.setLocalEnergy(mount.getLocalEnergy() - 10.0f);
                                bridge.addBiomass(player, 5);
                                dirty = true;
                            }
                        }
                    }
                }
                case MARTYRS_PROOF -> {
                    if (slot == InterfaceSlot.CHEST) {
                        hasChestMartyrBoost = true;
                    } else if (slot == InterfaceSlot.EYE) {
                        laceration += GrowthFormulaHelper.computeScaledEffect(3.2f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        projection += GrowthFormulaHelper.computeScaledEffect(2.6f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        float hpRatio = player.getHealth() / Math.max(1.0f, player.getMaxHealth());
                        if (hpRatio < 0.75f || cap.isBuffToggleActive()) {
                            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, true, false, false));
                        }
                    } else if (slot == InterfaceSlot.EAR) {
                        toxicity += GrowthFormulaHelper.computeScaledEffect(3.2f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                        laceration += GrowthFormulaHelper.computeScaledEffect(2.6f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult;
                    }
                }
            }
        }

        // Apply global multipliers from CHEST Infection Core and CHEST Martyr's Proof
        double globalBioMult = 1.0;
        if (hasChestInfectionMultiplier) {
            globalBioMult *= chestInfectionBoost;
        }
        if (hasChestMartyrBoost) {
            float hpRatio = Mth.clamp(player.getHealth() / Math.max(1.0f, player.getMaxHealth()), 0.0f, 1.0f);
            globalBioMult *= (1.0 + 0.50 * (1.0 - hpRatio));
        }
        laceration *= globalBioMult;
        projection *= globalBioMult;
        toxicity *= globalBioMult;

        updateModifier(player, ModAttributes.LACERATION.get(), BIO_LACERATION_UUID, "lsobodymod.bio_laceration", laceration);
        updateModifier(player, ModAttributes.PROJECTION.get(), BIO_PROJECTION_UUID, "lsobodymod.bio_projection", projection);
        updateModifier(player, ModAttributes.TOXICITY.get(), BIO_TOXICITY_UUID, "lsobodymod.bio_toxicity", toxicity);
        updateModifier(player, Attributes.ARMOR, BIO_ARMOR_UUID, "lsobodymod.bio_armor", armor);
        updateModifier(player, Attributes.ARMOR_TOUGHNESS, BIO_TOUGHNESS_UUID, "lsobodymod.bio_toughness", toughness);
        updateModifier(player, Attributes.KNOCKBACK_RESISTANCE, BIO_KB_RES_UUID, "lsobodymod.bio_kb_res", Math.min(0.6, kbRes));
        updateModifier(player, Attributes.MAX_HEALTH, BIO_MAX_HEALTH_UUID, "lsobodymod.bio_max_health", maxHealth);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        updateModifier(player, Attributes.ATTACK_SPEED, BIO_ATK_SPEED_UUID, "lsobodymod.bio_atk_speed", atkSpeed);
        updateModifier(player, Attributes.MOVEMENT_SPEED, BIO_MOVE_SPEED_UUID, "lsobodymod.bio_move_speed", moveSpeed);
        updateModifier(player, ForgeMod.ENTITY_REACH.get(), BIO_ENTITY_REACH_UUID, "lsobodymod.bio_entity_reach", entityReach);
        updateModifier(player, ForgeMod.STEP_HEIGHT_ADDITION.get(), BIO_STEP_HEIGHT_UUID, "lsobodymod.bio_step_height", stepHeight);

        if (dirty) {
            cap.markDirty();
        }
    }

    // --- Combat, Defensive Procs, Lethal Covenant, & Kill Rewards ---

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (BIO_PROC_GUARD.get() || event.getEntity() == null || event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getAmount() <= 0.0f) {
            return;
        }

        // A. Player dealing damage
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && event.getEntity() != attacker) {
            handleBioOutgoingAttack(attacker, event.getEntity(), event);
        }

        // B. Player taking damage
        if (event.getEntity() instanceof ServerPlayer defender) {
            handleBioIncomingDamage(defender, event);
        }
    }

    private static void handleBioOutgoingAttack(ServerPlayer player, LivingEntity target, LivingHurtEvent event) {
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || !target.isAlive()) {
            return;
        }
        float bioSU = getBioEquivalentSU(player, cap);
        float laceration = (float) player.getAttributeValue(ModAttributes.LACERATION.get());
        float projection = (float) player.getAttributeValue(ModAttributes.PROJECTION.get());
        float toxicity = (float) player.getAttributeValue(ModAttributes.TOXICITY.get());
        boolean dirty = false;

        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive() || !(mount.getOrganStack().getItem() instanceof BioOrganItem bioOrgan)) {
                continue;
            }
            SlotContext ctx = cap.getSlotContext(slot);
            float stabMult = Mth.clamp(mount.getLocalStability() / 100.0f, 0.25f, 1.0f);
            float siteMult = stabMult * getSymbioticMultiplier(ctx);

            switch (bioOrgan.getOrganType()) {
                case BONE_CLAW -> {
                    if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        float pierce = (GrowthFormulaHelper.computeEffectiveDamage(2.0f, 0.55f, 0.40f, cap, player, bioSU, 0.0f)
                                + 0.35f * laceration) * siteMult;
                        dealBioProcDamage(player, target, pierce, true);
                        UpperLimbWeaponHandler.applyBleed(target, Math.max(0.8f, (1.0f + 0.18f * laceration) * siteMult), 80);
                    }
                }
                case HOOK_SCYTHE -> {
                    if (slot == InterfaceSlot.BACK && player.isSprinting()) {
                        float cleave = (GrowthFormulaHelper.computeEffectiveDamage(2.5f, 0.55f, 0.40f, cap, player, bioSU, 0.0f)
                                + 0.40f * laceration) * stabMult;
                        AABB area = target.getBoundingBox().inflate(2.8, 1.0, 2.8);
                        for (LivingEntity other : player.level().getEntitiesOfClass(LivingEntity.class, area,
                                e -> e != player && e != target && e.isAlive() && !e.isAlliedTo(player))) {
                            dealBioProcDamage(player, other, cleave, false);
                            UpperLimbWeaponHandler.applyBleed(other, Math.max(0.8f, 0.16f * laceration), 60);
                        }
                    }
                }
                case VENOM_GLAND -> {
                    if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                        boolean alreadyPoisoned = target.hasEffect(MobEffects.POISON);
                        int amp = toxicity >= 12.0f ? 2 : (toxicity >= 6.0f ? 1 : 0);
                        int dur = Math.min(240, Math.round((80.0f + toxicity * 8.0f) * siteMult));
                        target.addEffect(new MobEffectInstance(MobEffects.POISON, dur, amp));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, Math.max(60, dur / 2), 0));
                        if (toxicity >= 10.0f) {
                            target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
                        }
                        if (alreadyPoisoned) {
                            float burst = (1.5f + 0.30f * toxicity) * siteMult;
                            event.setAmount(event.getAmount() + burst);
                        }
                    } else if (slot == InterfaceSlot.EYE) {
                        if (target.distanceToSqr(player) <= 64.0) {
                            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
                            target.addEffect(new MobEffectInstance(MobEffects.POISON, Math.round(80 * stabMult), 0));
                        }
                    }
                }
                case BIOMASS_CANNON -> {
                    if ((slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER) && cap.isBuffToggleActive()) {
                        int count = CANNON_HIT_COUNTER.merge(player.getUUID(), 1, Integer::sum);
                        if (count % 3 == 0) {
                            Vec3 dir = target.getEyePosition().subtract(player.getEyePosition()).normalize();
                            float spineDmg = (GrowthFormulaHelper.computeEffectiveDamage(2.5f, 0.50f, 0.40f, cap, player, bioSU, 0.0f)
                                    + 0.30f * projection) * siteMult;
                            spawnBioNeedle(player, dir, spineDmg, toxicity, laceration, 2.0f);
                        }
                    }
                }
                case BROOD_POUCH -> {
                    if (slot == InterfaceSlot.BACK && mount.getLocalEnergy() >= 1.0f) {
                        mount.setLocalEnergy(mount.getLocalEnergy() - 1.0f);
                        dirty = true;
                        float larvaDmg = (GrowthFormulaHelper.computeEffectiveDamage(2.5f, 0.50f, 0.40f, cap, player, bioSU, 0.0f)
                                + 0.30f * (projection + toxicity)) * stabMult;
                        launchBroodLarvae(player, target.position(), larvaDmg, toxicity);
                    }
                }
                case MARTYRS_PROOF -> {
                    if (slot == InterfaceSlot.EYE) {
                        if (target.hasEffect(MobEffects.GLOWING)) {
                            event.setAmount(event.getAmount() * 1.15f);
                        }
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                    }
                }
                default -> {
                }
            }
        }

        if (dirty) {
            cap.markDirty();
        }
    }

    private static void handleBioIncomingDamage(ServerPlayer player, LivingHurtEvent event) {
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        float bioSU = getBioEquivalentSU(player, cap);
        float laceration = (float) player.getAttributeValue(ModAttributes.LACERATION.get());
        float projection = (float) player.getAttributeValue(ModAttributes.PROJECTION.get());
        float toxicity = (float) player.getAttributeValue(ModAttributes.TOXICITY.get());
        long now = player.level().getGameTime();
        boolean dirty = false;

        // Bio Prosthetic Foot fall cushioning
        if (event.getSource().is(DamageTypes.FALL)) {
            int bioFeet = 0;
            for (ProstheticSlot fs : new ProstheticSlot[]{ProstheticSlot.LEFT_FOOT, ProstheticSlot.RIGHT_FOOT}) {
                LimbState ls = cap.getLimbState(fs);
                if (!ls.isAmputated() && ls.getTrackType() == LimbTrackType.BIO_PROSTHETIC
                        && ls.getProstheticStack().is(ModItems.BIO_PROSTHETIC_FOOT.get())
                        && ls.getStability() >= 20.0f) {
                    bioFeet++;
                }
            }
            if (bioFeet > 0) {
                float reduction = Math.min(0.65f,
                        GrowthFormulaHelper.computeScaledEffect(0.20f * bioFeet, 0.30f, 0.20f, cap, bioSU, 0.0f));
                event.setAmount(event.getAmount() * (1.0f - reduction));
            }
        }

        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive() || !(mount.getOrganStack().getItem() instanceof BioOrganItem bioOrgan)) {
                continue;
            }
            SlotContext ctx = cap.getSlotContext(slot);
            float stabMult = Mth.clamp(mount.getLocalStability() / 100.0f, 0.25f, 1.0f);
            float siteMult = stabMult * getSymbioticMultiplier(ctx);

            switch (bioOrgan.getOrganType()) {
                case CALCIFIED_CORE -> {
                    if (slot.isPrimaryCoreSlot() && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                        float dr = Math.min(0.30f,
                                GrowthFormulaHelper.computeScaledEffect(0.12f, 0.45f, 0.35f, cap, bioSU, 0.0f) * stabMult);
                        event.setAmount(event.getAmount() * (1.0f - dr));
                    }
                }
                case BONE_CLAW -> {
                    if ((slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER)
                            && event.getSource().getDirectEntity() instanceof LivingEntity meleeAttacker
                            && meleeAttacker != player && meleeAttacker.isAlive()) {
                        Long prev = LAST_THORNS_TICK.get(player.getUUID());
                        if (prev == null || now - prev >= 15L) {
                            LAST_THORNS_TICK.put(player.getUUID(), now);
                            float thorns = (GrowthFormulaHelper.computeEffectiveDamage(2.2f, 0.45f, 0.35f, cap, player, bioSU, 0.0f)
                                    + 0.30f * laceration) * siteMult;
                            dealBioProcDamage(player, meleeAttacker, thorns, false);
                            UpperLimbWeaponHandler.applyBleed(meleeAttacker, Math.max(0.8f, 0.16f * laceration), 60);
                        }
                    }
                }
                case FUNGAL_SAC -> {
                    if (slot == InterfaceSlot.BACK) {
                        Long prev = LAST_SPORE_BURST_TICK.get(player.getUUID());
                        if (prev == null || now - prev >= 60L) {
                            LAST_SPORE_BURST_TICK.put(player.getUUID(), now);
                            eruptSporeCloud(player, cap, 3.5, toxicity, stabMult, false);
                        }
                    }
                }
                case BROOD_POUCH -> {
                    if (slot == InterfaceSlot.BACK && mount.getLocalEnergy() >= 1.0f) {
                        mount.setLocalEnergy(mount.getLocalEnergy() - 1.0f);
                        dirty = true;
                        float larvaDmg = (GrowthFormulaHelper.computeEffectiveDamage(2.2f, 0.45f, 0.35f, cap, player, bioSU, 0.0f)
                                + 0.28f * (projection + toxicity)) * stabMult;
                        launchBroodLarvae(player, player.position(), larvaDmg, toxicity);
                    }
                }
                case MARTYRS_PROOF -> {
                    if (slot == InterfaceSlot.EAR) {
                        Long prev = LAST_AGONY_PULSE_TICK.get(player.getUUID());
                        if (prev == null || now - prev >= 40L) {
                            LAST_AGONY_PULSE_TICK.put(player.getUUID(), now);
                            IBiomassBridge bridge = BiomassBridgeRegistry.get();
                            if (bridge.isFungified(player)) {
                                int bioGain = Math.max(1, Math.min(3, Math.round(event.getAmount() * 0.4f)));
                                bridge.addBiomass(player, bioGain);
                            }
                            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0, false, false, true));
                            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0, false, false, true));
                            float pulseDmg = (GrowthFormulaHelper.computeEffectiveDamage(2.2f, 0.45f, 0.35f, cap, player, bioSU, 0.0f)
                                    + 0.25f * (laceration + toxicity)) * stabMult;
                            AABB box = player.getBoundingBox().inflate(4.0, 2.0, 4.0);
                            for (LivingEntity foe : player.level().getEntitiesOfClass(LivingEntity.class, box,
                                    e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                                dealBioProcDamage(player, foe, pulseDmg, true);
                            }
                            player.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM,
                                    player.getX(), player.getY() + 1.0, player.getZ(),
                                    1, 0.0, 0.0, 0.0, 0.0);
                        }
                    }
                }
                default -> {
                }
            }
        }

        if (dirty) {
            cap.markDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (player.getHealth() - event.getAmount() > 0.5f) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        OrganMountState chest = cap.getOrganMount(InterfaceSlot.CHEST);
        if (!chest.isActive() || !chest.getOrganStack().is(ModItems.MARTYRS_PROOF.get())) {
            return;
        }

        long now = player.level().getGameTime();
        long cdUntil = player.getPersistentData().getLong(TAG_MARTYR_COOLDOWN);
        if (now < cdUntil) {
            return;
        }

        float bioSU = getBioEquivalentSU(player, cap);
        float laceration = (float) player.getAttributeValue(ModAttributes.LACERATION.get());
        float shield = Math.min(20.0f,
                GrowthFormulaHelper.computeScaledEffect(8.0f, 0.55f, 0.45f, cap, bioSU, 0.0f));

        event.setAmount(0.0f);
        player.setHealth(Math.min(player.getMaxHealth(), 2.0f));
        player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), shield));
        player.removeEffect(MobEffects.POISON);
        player.removeEffect(MobEffects.WITHER);
        player.removeEffect(MobEffects.WEAKNESS);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);

        chest.setLocalStability(chest.getLocalStability() - 15.0f);
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        if (bridge.isFungified(player)) {
            int avail = bridge.getBiomass(player);
            if (avail > 0) {
                bridge.consumeBiomass(player, Math.min(8, avail));
            }
        }

        float novaDmg = GrowthFormulaHelper.computeEffectiveDamage(6.5f, 0.70f, 0.55f, cap, player, bioSU, 0.0f)
                + 0.60f * laceration;
        AABB area = player.getBoundingBox().inflate(4.5, 2.5, 4.5);
        for (LivingEntity foe : player.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            dealBioProcDamage(player, foe, novaDmg, true);
            Vec3 away = foe.position().subtract(player.position()).normalize();
            foe.push(away.x * 0.9, 0.35, away.z * 0.9);
            foe.hurtMarked = true;
        }

        player.getPersistentData().putLong(TAG_MARTYR_COOLDOWN, now + 3600L);
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                player.getX(), player.getY() + 1.0, player.getZ(),
                24, 0.8, 0.8, 0.8, 0.25);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.9f, 0.85f);
        player.displayClientMessage(Component.translatable("message.lsobodymod.martyrs_proof_triggered"), true);
        PlayerLimbsMenu.syncCapability(player, cap);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || event.getEntity() == killer) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(killer).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        float bioSU = getBioEquivalentSU(killer, cap);
        IBiomassBridge bridge = BiomassBridgeRegistry.get();

        OrganMountState chest = cap.getOrganMount(InterfaceSlot.CHEST);
        if (chest.isActive() && chest.getOrganStack().is(ModItems.INFECTION_CORE.get()) && bridge.isFungified(killer)) {
            int gain = Math.max(2, Math.min(8, Math.round(
                    GrowthFormulaHelper.computeScaledEffect(2.5f, 0.50f, 0.40f, cap, bioSU, 0.0f))));
            bridge.addBiomass(killer, gain);
        }

        for (InterfaceSlot abd : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState m = cap.getOrganMount(abd);
            if (m.isActive() && m.getOrganStack().is(ModItems.ABYSSAL_MAW.get())) {
                float heal = GrowthFormulaHelper.computeScaledEffect(2.0f, 0.45f, 0.35f, cap, bioSU, 0.0f);
                killer.heal(heal);
                killer.getFoodData().eat(1, 0.3f);
            }
        }
    }

    // --- Active Bio Organ Skills (routed from ActiveSkillHandler -> BioOrganItem) ---

    public static int triggerActiveBioOrganSkill(ServerPlayer player,
                                                 IBodyModificationCapability cap,
                                                 BioOrganItem.BioOrganType type,
                                                 InterfaceSlot slot) {
        OrganMountState mount = cap.getOrganMount(slot);
        if (!mount.isActive()) {
            return 0;
        }
        SlotContext ctx = cap.getSlotContext(slot);
        float stabMult = Mth.clamp(mount.getLocalStability() / 100.0f, 0.25f, 1.0f);
        float siteMult = stabMult * getSymbioticMultiplier(ctx);
        float bioSU = getBioEquivalentSU(player, cap);
        float laceration = (float) player.getAttributeValue(ModAttributes.LACERATION.get());
        float projection = (float) player.getAttributeValue(ModAttributes.PROJECTION.get());
        float toxicity = (float) player.getAttributeValue(ModAttributes.TOXICITY.get());
        ServerLevel level = player.serverLevel();

        return switch (type) {
            case HOOK_SCYTHE -> {
                if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                    consumeBioSkillCost(player, cap, 2, 1.0f);
                    double range = Math.min(16.0,
                            GrowthFormulaHelper.computeScaledEffect(8.0f, 0.35f, 0.25f, cap, bioSU, 0.0f) + 0.35 * projection);
                    LivingEntity hooked = findLookTarget(player, range, 1.4);
                    if (hooked != null) {
                        Vec3 pull = player.position().subtract(hooked.position());
                        double dist = pull.length();
                        Vec3 vel = dist > 0.1 ? pull.normalize().scale(Math.min(1.6, 0.65 + dist * 0.12)) : Vec3.ZERO;
                        hooked.setDeltaMovement(vel.x, Math.max(0.32, vel.y + 0.25), vel.z);
                        hooked.hurtMarked = true;
                        float hookDmg = (GrowthFormulaHelper.computeEffectiveDamage(4.0f, 0.60f, 0.45f, cap, player, bioSU, 0.0f)
                                + 0.50f * laceration) * siteMult;
                        dealBioProcDamage(player, hooked, hookDmg, false);
                        UpperLimbWeaponHandler.applyBleed(hooked, Math.max(1.0f, (1.4f + 0.22f * laceration) * siteMult), 100);
                        hooked.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                        spawnLineParticles(level, player.getEyePosition(), hooked.getEyePosition(), ParticleTypes.CRIMSON_SPORE, 14);
                    }
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 0.9f, 0.7f);
                    yield 80;
                } else if (slot == InterfaceSlot.BACK) {
                    consumeBioSkillCost(player, cap, 3, 1.2f);
                    float spinDmg = (GrowthFormulaHelper.computeEffectiveDamage(5.5f, 0.65f, 0.50f, cap, player, bioSU, 0.0f)
                            + 0.55f * laceration) * stabMult;
                    AABB box = player.getBoundingBox().inflate(3.8, 1.6, 3.8);
                    for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, box,
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        dealBioProcDamage(player, foe, spinDmg, false);
                        UpperLimbWeaponHandler.applyBleed(foe, Math.max(1.0f, 0.20f * laceration), 80);
                        Vec3 away = foe.position().subtract(player.position()).normalize();
                        foe.push(away.x * 0.85, 0.25, away.z * 0.85);
                        foe.hurtMarked = true;
                    }
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            6, 1.8, 0.3, 1.8, 0.0);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.65f);
                    yield 90;
                }
                yield 0;
            }
            case BIOMASS_CANNON -> {
                consumeBioSkillCost(player, cap, 3, 1.2f);
                Vec3 look = player.getLookAngle().normalize();
                if (slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER) {
                    float globDmg = (GrowthFormulaHelper.computeEffectiveDamage(6.0f, 0.70f, 0.55f, cap, player, bioSU, 0.0f)
                            + 0.55f * projection + 0.35f * toxicity) * siteMult;
                    Snowball glob = new Snowball(level, player);
                    glob.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                    float speed = Math.min(2.4f, 1.45f + 0.04f * projection);
                    glob.shoot(look.x, look.y, look.z, speed, 1.0f);
                    CompoundTag tag = glob.getPersistentData();
                    tag.putBoolean(TAG_ACID_GLOB, true);
                    tag.putFloat(TAG_BIO_PROJ_DMG, globDmg);
                    tag.putFloat(TAG_BIO_PROJ_TOX, toxicity * siteMult);
                    level.addFreshEntity(glob);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.LLAMA_SPIT, SoundSource.PLAYERS, 1.0f, 0.6f);
                    yield 70;
                } else if (slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM) {
                    float needleDmg = (GrowthFormulaHelper.computeEffectiveDamage(3.2f, 0.55f, 0.45f, cap, player, bioSU, 0.0f)
                            + 0.35f * projection + 0.25f * laceration) * siteMult;
                    float speed = Math.min(2.8f, 1.9f + 0.05f * projection);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 spread = look.yRot(i * 0.08f).normalize();
                        spawnBioNeedle(player, spread, needleDmg, toxicity * siteMult, laceration * siteMult, speed);
                    }
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.85f, 1.35f);
                    yield 50;
                }
                yield 0;
            }
            case ABYSSAL_MAW -> {
                if (slot != InterfaceSlot.CHEST) {
                    yield 0;
                }
                consumeBioSkillCost(player, cap, 2, 0.8f);
                Vec3 look = player.getLookAngle().normalize();
                Vec3 biteCenter = player.getEyePosition().add(look.scale(1.8));
                AABB area = new AABB(biteCenter, biteCenter).inflate(2.2);
                float baseBite = (GrowthFormulaHelper.computeEffectiveDamage(6.5f, 0.70f, 0.55f, cap, player, bioSU, 0.0f)
                        + 0.65f * laceration) * stabMult;
                int hits = 0;
                for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, area,
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    float hpRatio = foe.getHealth() / Math.max(1.0f, foe.getMaxHealth());
                    float dmg = hpRatio < 0.35f ? baseBite * 1.50f : baseBite;
                    if (dealBioProcDamage(player, foe, dmg, false)) {
                        hits++;
                        UpperLimbWeaponHandler.applyBleed(foe, Math.max(1.2f, 0.22f * laceration), 80);
                    }
                }
                if (hits > 0) {
                    player.heal(Math.min(10.0f, 2.5f * hits * stabMult));
                    player.getFoodData().eat(Math.min(6, hits * 2), 0.5f);
                    IBiomassBridge bridge = BiomassBridgeRegistry.get();
                    if (bridge.isFungified(player)) {
                        int gain = Math.min(8, Math.max(3, hits * 3));
                        bridge.addBiomass(player, gain);
                    }
                }
                level.sendParticles(ParticleTypes.CRIT,
                        biteCenter.x, biteCenter.y, biteCenter.z,
                        16, 0.7, 0.5, 0.7, 0.15);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 1.0f, 0.8f);
                yield 90;
            }
            case FUNGAL_SAC -> {
                if (slot != InterfaceSlot.BACK) {
                    yield 0;
                }
                consumeBioSkillCost(player, cap, 3, 1.0f);
                eruptSporeCloud(player, cap, 5.0, toxicity, stabMult, true);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1, false, false, true));
                IBiomassBridge bridge = BiomassBridgeRegistry.get();
                if (bridge.isFungified(player)) {
                    bridge.addBiomass(player, 4);
                }
                yield 120;
            }
            default -> 0;
        };
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile == null || projectile.level().isClientSide()) {
            return;
        }
        CompoundTag data = projectile.getPersistentData();
        boolean isGlob = data.getBoolean(TAG_ACID_GLOB);
        boolean isNeedle = data.getBoolean(TAG_BONE_NEEDLE);
        if (!isGlob && !isNeedle) {
            return;
        }
        if (!(projectile.level() instanceof ServerLevel level)) {
            return;
        }
        Entity owner = projectile.getOwner();
        ServerPlayer shooter = owner instanceof ServerPlayer sp ? sp : null;
        float dmg = Math.max(1.0f, data.getFloat(TAG_BIO_PROJ_DMG));
        float tox = Math.max(0.0f, data.getFloat(TAG_BIO_PROJ_TOX));
        float lac = Math.max(0.0f, data.getFloat(TAG_BIO_PROJ_LAC));

        if (isGlob) {
            Vec3 pos = event.getRayTraceResult().getLocation();
            AABB box = new AABB(pos, pos).inflate(3.2);
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && (shooter == null || (e != shooter && !e.isAlliedTo(shooter))))) {
                if (shooter != null) {
                    dealBioProcDamage(shooter, foe, dmg, false);
                } else {
                    foe.hurt(level.damageSources().magic(), dmg);
                }
                foe.addEffect(new MobEffectInstance(MobEffects.POISON, Math.min(200, Math.round(80 + tox * 6.0f)), tox >= 8.0f ? 1 : 0));
                foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
            }
            level.sendParticles(ParticleTypes.ITEM_SLIME, pos.x, pos.y + 0.2, pos.z, 24, 1.1, 0.5, 1.1, 0.12);
            level.sendParticles(ParticleTypes.SNEEZE, pos.x, pos.y + 0.3, pos.z, 12, 1.0, 0.4, 1.0, 0.04);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.7f);
        } else {
            if (event.getRayTraceResult() instanceof EntityHitResult ehr
                    && ehr.getEntity() instanceof LivingEntity target
                    && target.isAlive()
                    && (shooter == null || (target != shooter && !target.isAlliedTo(shooter)))) {
                if (shooter != null) {
                    dealBioProcDamage(shooter, target, dmg, true);
                } else {
                    target.hurt(level.damageSources().magic(), dmg);
                }
                if (tox > 0.5f) {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, Math.min(160, Math.round(60 + tox * 5.0f)), 0));
                }
                if (lac > 0.5f) {
                    UpperLimbWeaponHandler.applyBleed(target, Math.max(0.8f, 0.18f * lac), 60);
                }
            }
            Vec3 pos = event.getRayTraceResult().getLocation();
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 6, 0.15, 0.15, 0.15, 0.06);
        }

        projectile.discard();
    }

    // --- Internal Helpers ---

    private static void spawnBioNeedle(ServerPlayer player,
                                       Vec3 dir,
                                       float dmg,
                                       float tox,
                                       float lac,
                                       float speed) {
        ServerLevel level = player.serverLevel();
        Snowball needle = new Snowball(level, player);
        needle.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
        needle.shoot(dir.x, dir.y, dir.z, speed, 0.5f);
        CompoundTag tag = needle.getPersistentData();
        tag.putBoolean(TAG_BONE_NEEDLE, true);
        tag.putFloat(TAG_BIO_PROJ_DMG, dmg);
        tag.putFloat(TAG_BIO_PROJ_TOX, tox);
        tag.putFloat(TAG_BIO_PROJ_LAC, lac);
        level.addFreshEntity(needle);
    }

    private static void launchBroodLarvae(ServerPlayer player, Vec3 center, float dmg, float toxicity) {
        ServerLevel level = player.serverLevel();
        AABB box = new AABB(center, center).inflate(5.0, 2.5, 5.0);
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player));
        int hits = 0;
        for (LivingEntity foe : foes) {
            if (hits >= 2) {
                break;
            }
            dealBioProcDamage(player, foe, dmg, false);
            foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            foe.addEffect(new MobEffectInstance(MobEffects.POISON, Math.min(140, Math.round(50 + toxicity * 5.0f)), 0));
            spawnLineParticles(level, player.getEyePosition(), foe.getEyePosition(), ParticleTypes.SPORE_BLOSSOM_AIR, 8);
            hits++;
        }
        if (hits > 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEE_STING, SoundSource.PLAYERS, 0.8f, 0.9f);
        }
    }

    private static void eruptSporeCloud(ServerPlayer player,
                                        IBodyModificationCapability cap,
                                        double radius,
                                        float toxicity,
                                        float stabMult,
                                        boolean heavy) {
        ServerLevel level = player.serverLevel();
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        int stage = bridge.isFungified(player) ? bridge.getEvolutionStage(player) : 0;
        int poisonAmp = (heavy || toxicity >= 10.0f || stage >= 3) ? 1 : 0;
        int dur = Math.min(240, Math.round((80.0f + toxicity * 6.0f + stage * 15.0f) * stabMult));

        AABB box = player.getBoundingBox().inflate(radius, 2.5, radius);
        for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            foe.addEffect(new MobEffectInstance(MobEffects.POISON, dur, poisonAmp));
            foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Math.max(60, dur / 2), heavy ? 1 : 0));
            if (heavy) {
                float bioSU = getBioEquivalentSU(player, cap);
                float cloudDmg = (GrowthFormulaHelper.computeEffectiveDamage(2.5f, 0.45f, 0.35f, cap, player, bioSU, 0.0f)
                        + 0.25f * toxicity) * stabMult;
                dealBioProcDamage(player, foe, cloudDmg, true);
            }
        }
        level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR,
                player.getX(), player.getY() + 1.0, player.getZ(),
                heavy ? 36 : 18, radius * 0.45, 0.7, radius * 0.45, 0.05);
        level.sendParticles(ParticleTypes.SNEEZE,
                player.getX(), player.getY() + 0.9, player.getZ(),
                heavy ? 20 : 10, radius * 0.35, 0.5, radius * 0.35, 0.04);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 0.85f, 0.85f);
    }

    @Nullable
    private static LivingEntity findLookTarget(ServerPlayer player, double maxRange, double coneRadius) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(maxRange));
        AABB search = player.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(coneRadius);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (LivingEntity candidate : player.level().getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            Vec3 toTarget = candidate.getEyePosition().subtract(eye);
            double proj = toTarget.dot(look);
            if (proj <= 0.5 || proj > maxRange) {
                continue;
            }
            Vec3 closest = eye.add(look.scale(proj));
            double perpDist = closest.distanceTo(candidate.getEyePosition());
            if (perpDist <= coneRadius + candidate.getBbWidth() * 0.5 && proj < bestDist) {
                bestDist = proj;
                best = candidate;
            }
        }
        return best;
    }

    private static void spawnLineParticles(ServerLevel level, Vec3 from, Vec3 to,
                                           net.minecraft.core.particles.ParticleOptions particle, int steps) {
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            double x = Mth.lerp(t, from.x, to.x);
            double y = Mth.lerp(t, from.y, to.y);
            double z = Mth.lerp(t, from.z, to.z);
            level.sendParticles(particle, x, y, z, 1, 0.04, 0.04, 0.04, 0.01);
        }
    }

    private static boolean restoreGlobalBioStability(IBodyModificationCapability cap, float amount) {
        boolean changed = false;
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.getTrackType() == LimbTrackType.BIO_PROSTHETIC && limb.getStability() < 100.0f) {
                limb.setStability(limb.getStability() + amount);
                changed = true;
            }
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasOrgan() && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO) && mount.getLocalStability() < 100.0f) {
                mount.setLocalStability(mount.getLocalStability() + amount);
                changed = true;
            }
        }
        return changed;
    }

    @Nullable
    private static BodyPartEnum findMostDamagedNonMechPart(IBodyModificationCapability cap,
                                                           @Nullable IBodyDamageCapability lsoCap) {
        if (lsoCap == null) {
            return null;
        }
        BodyPartEnum worst = null;
        float worstRatio = 1.0f;
        for (BodyPartEnum part : BodyPartEnum.values()) {
            LimbTrackType track = cap.getBodyPartTrack(part);
            if (track == LimbTrackType.MECH_PROSTHETIC || track == LimbTrackType.AMPUTATED) {
                continue;
            }
            float dmg = lsoCap.getBodyPartDamage(part);
            if (dmg <= 0.01f) {
                continue;
            }
            float ratio = lsoCap.getBodyPartHealthRatio(part);
            if (ratio < worstRatio) {
                worstRatio = ratio;
                worst = part;
            }
        }
        return worst;
    }

    @Nullable
    private static BodyPartEnum findCriticallyInjuredNonMechPart(IBodyModificationCapability cap,
                                                                 @Nullable IBodyDamageCapability lsoCap,
                                                                 float threshold) {
        if (lsoCap == null) {
            return null;
        }
        for (BodyPartEnum part : BodyPartEnum.values()) {
            LimbTrackType track = cap.getBodyPartTrack(part);
            if (track == LimbTrackType.MECH_PROSTHETIC || track == LimbTrackType.AMPUTATED) {
                continue;
            }
            if (lsoCap.getBodyPartHealthRatio(part) < threshold) {
                return part;
            }
        }
        return null;
    }

    private static void updateModifier(Player player,
                                       Attribute attribute,
                                       UUID uuid,
                                       String name,
                                       double value) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        double safeValue = Double.isFinite(value) ? value : 0.0;
        AttributeModifier existing = instance.getModifier(uuid);
        if (Math.abs(safeValue) < 1e-4) {
            if (existing != null) {
                instance.removeModifier(uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - safeValue) < 1e-4) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(uuid);
        }
        instance.addTransientModifier(new AttributeModifier(uuid, name, safeValue, AttributeModifier.Operation.ADDITION));
    }
}
