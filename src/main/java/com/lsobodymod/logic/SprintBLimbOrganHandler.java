package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.network.MovementContextPacket;
import com.lsobodymod.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative logic handler for Sprint B Batch 2 lower limbs and shoulder/forearm/back/abdomen organs:
 * <ul>
 *     <li>{@code pneumatic_leap_leg}: step height + speed + mid-air double jump</li>
 *     <li>{@code anchored_heavy_foot}: fall reduction, knockback resistance, fluid/belt push immunity, sneak shockwave</li>
 *     <li>{@code fluid_turbine_foot}: underwater swim speed + water/fuel jet dash</li>
 *     <li>{@code shear_buffer_pin}: snaps to survive a single lethal/burst hit</li>
 *     <li>{@code shoulder_exhaust_vent}: passive thermal bleed-off</li>
 *     <li>{@code shoulder_rivet_gun}: high-SU hot rivet follow-up volley on attack</li>
 *     <li>{@code flywheel_accumulator}: surplus-SU kinetic charge dumped into heavy melee shockwave</li>
 *     <li>{@code slag_spitter_sac}: heat-scaled melee fire &amp; molten slag splash</li>
 *     <li>{@code waterjet_nozzle}: melee fluid injection / flame jet / water cutter</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SprintBLimbOrganHandler {
    private static final UUID LEAP_STEP_UUID = UUID.fromString("b2c3d4e5-2222-4000-8000-000000000001");
    private static final UUID LEAP_SPEED_UUID = UUID.fromString("b2c3d4e5-2222-4000-8000-000000000002");
    private static final UUID ANCHOR_KB_UUID = UUID.fromString("b2c3d4e5-2222-4000-8000-000000000003");
    private static final UUID TURBINE_SWIM_UUID = UUID.fromString("b2c3d4e5-2222-4000-8000-000000000004");

    private static final long DOUBLE_JUMP_COOLDOWN_TICKS = 16L;
    private static final long TURBINE_DASH_COOLDOWN_TICKS = 25L;
    private static final long RIVET_GUN_COOLDOWN_TICKS = 12L;

    private static final Map<UUID, Long> LAST_DOUBLE_JUMP_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_TURBINE_DASH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RIVET_GUN_TICK = new ConcurrentHashMap<>();

    private static final ThreadLocal<Boolean> BONUS_PROC_GUARD = ThreadLocal.withInitial(() -> false);

    private SprintBLimbOrganHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            UUID id = event.getEntity().getUUID();
            LAST_DOUBLE_JUMP_TICK.remove(id);
            LAST_TURBINE_DASH_TICK.remove(id);
            LAST_RIVET_GUN_TICK.remove(id);
        }
    }

    public static int countFunctionalLimbItem(Player player,
                                              IBodyModificationCapability cap,
                                              Item targetItem,
                                              boolean requirePowered) {
        if (cap == null || targetItem == null) {
            return 0;
        }
        int count = 0;
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated() || limb.getTrackType() != LimbTrackType.MECH_PROSTHETIC) {
                continue;
            }
            if (limb.getStructuralDurability() <= 0.0f) {
                continue;
            }
            if (!limb.getProstheticStack().is(targetItem)) {
                continue;
            }
            if (requirePowered && !PowerAndCoreLogic.isLimbPowered(cap, slot)
                    && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
                continue;
            }
            count++;
        }
        return count;
    }

    public static boolean hasFunctionalAnchoredFoot(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null && countFunctionalLimbItem(player, cap, ModItems.ANCHORED_HEAVY_FOOT.get(), false) > 0;
    }

    public static int countActiveShoulderExhaustVents(IBodyModificationCapability cap) {
        if (cap == null) {
            return 0;
        }
        int count = 0;
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_SHOULDER, InterfaceSlot.RIGHT_SHOULDER}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.isActive() && mount.getOrganStack().is(ModItems.SHOULDER_EXHAUST_VENT.get())) {
                count++;
            }
        }
        return count;
    }

    public static Vec3 computeDoubleJumpVelocity(Player player, IBodyModificationCapability cap, int leapCount) {
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float vy = GrowthFormulaHelper.computeScaledEffect(0.52f, 0.25f, 0.30f, cap, availSU, upkeepSU)
                * (leapCount >= 2 ? 1.22f : 1.0f);
        vy = Math.min(1.05f, vy);
        Vec3 cur = player.getDeltaMovement();
        Vec3 lookHoriz = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
        if (lookHoriz.lengthSqr() > 1e-4) {
            lookHoriz = lookHoriz.normalize().scale(0.22);
        }
        return new Vec3(cur.x + lookHoriz.x, Math.max(cur.y * 0.25 + vy, vy), cur.z + lookHoriz.z);
    }

    public static Vec3 computeTurbineDashVelocity(Player player,
                                                  IBodyModificationCapability cap,
                                                  int turbineCount,
                                                  FluidStack fluid) {
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        boolean isFuel = FuelHelper.isCombustibleFluid(fluid) && fluid.getAmount() >= 25;
        float baseThrust = isFuel ? 1.35f : 1.05f;
        float thrust = GrowthFormulaHelper.computeScaledEffect(
                baseThrust, isFuel ? 0.35f : 0.30f, isFuel ? 0.40f : 0.35f, cap, availSU, upkeepSU
        ) * (turbineCount >= 2 ? 1.25f : 1.0f);
        thrust = Math.min(2.2f, thrust);

        Vec3 dir = player.getLookAngle().normalize();
        if (!player.isInWater()) {
            Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
            if (horiz.lengthSqr() > 1e-4) {
                dir = horiz.normalize();
            }
            return new Vec3(dir.x * thrust, Math.max(0.28, player.getDeltaMovement().y + 0.18), dir.z * thrust);
        }
        return dir.scale(thrust);
    }

    public static void handleMovementAction(ServerPlayer player, MovementContextPacket.Action action) {
        if (player == null || action == null || !player.isAlive() || player.isSpectator()
                || player.getAbilities().flying || player.isPassenger() || LimbMobilityHandler.mustCrawl(player)) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        long now = player.level().getGameTime();
        ServerLevel level = player.serverLevel();

        if (action == MovementContextPacket.Action.AIR_DOUBLE_JUMP) {
            if (player.onGround() || player.isInWater() || player.isInLava()) {
                return;
            }
            Long prev = LAST_DOUBLE_JUMP_TICK.get(player.getUUID());
            if (prev != null && now >= prev && now - prev < DOUBLE_JUMP_COOLDOWN_TICKS) {
                return;
            }
            int leapCount = countFunctionalLimbItem(player, cap, ModItems.PNEUMATIC_LEAP_LEG.get(), true);
            if (leapCount <= 0) {
                return;
            }

            boolean paid = false;
            if (cap.getAirBuffer() >= 4.0f) {
                paid = PowerAndCoreLogic.consumeAirShield(cap, 4.0f) > 0.0f;
            } else if (PowerAndCoreLogic.consumePower(cap, null, 6.0f)) {
                paid = true;
            } else if (PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f) {
                player.causeFoodExhaustion(0.35f);
                paid = true;
            }
            if (!paid) {
                return;
            }

            LAST_DOUBLE_JUMP_TICK.put(player.getUUID(), now);
            Vec3 vel = computeDoubleJumpVelocity(player, cap, leapCount);
            player.setDeltaMovement(vel);
            player.fallDistance = 0.0f;
            player.hurtMarked = true;
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(),
                    12, 0.35, 0.1, 0.35, 0.08);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.65f, 1.35f);
            PlayerLimbsMenu.syncCapability(player, cap);
            return;
        }

        if (action == MovementContextPacket.Action.TURBINE_JET_DASH) {
            Long prev = LAST_TURBINE_DASH_TICK.get(player.getUUID());
            if (prev != null && now >= prev && now - prev < TURBINE_DASH_COOLDOWN_TICKS) {
                return;
            }
            int turbineCount = countFunctionalLimbItem(player, cap, ModItems.FLUID_TURBINE_FOOT.get(), true);
            if (turbineCount <= 0) {
                return;
            }

            FluidStack fluid = FluidSacHandler.getImplantedFluid(cap);
            boolean fuelJet = FuelHelper.isCombustibleFluid(fluid) && fluid.getAmount() >= 25;
            boolean waterSacJet = !fuelJet && FluidSacHandler.isPlainWater(fluid) && fluid.getAmount() >= 50;
            boolean ambientWaterJet = !fuelJet && !waterSacJet && player.isInWater();

            if (!fuelJet && !waterSacJet && !ambientWaterJet) {
                return;
            }

            if (fuelJet) {
                FluidSacHandler.drainImplanted(cap, 25, true);
            } else if (waterSacJet) {
                FluidSacHandler.drainImplanted(cap, 50, true);
            } else {
                if (!PowerAndCoreLogic.consumePower(cap, null, 4.0f)
                        && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
                    return;
                }
            }

            LAST_TURBINE_DASH_TICK.put(player.getUUID(), now);
            Vec3 dash = computeTurbineDashVelocity(player, cap, turbineCount, fluid);
            player.setDeltaMovement(dash);
            player.fallDistance = 0.0f;
            player.hurtMarked = true;

            if (fuelJet) {
                level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.2, player.getZ(),
                        16, 0.3, 0.2, 0.3, 0.12);
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(),
                        8, 0.3, 0.2, 0.3, 0.05);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.75f, 1.15f);
            } else {
                level.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 0.3, player.getZ(),
                        18, 0.35, 0.2, 0.35, 0.15);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.7f, 1.25f);
            }
            PlayerLimbsMenu.syncCapability(player, cap);
        }
    }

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

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
        float rStress = GrowthFormulaHelper.getSurplusStressFactor(availSU, upkeepSU);
        boolean crawling = LimbMobilityHandler.mustCrawl(player);

        // 1. Lower limb dynamic attributes
        int leapLegs = crawling ? 0 : countFunctionalLimbItem(player, cap, ModItems.PNEUMATIC_LEAP_LEG.get(), true);
        int anchorFeet = countFunctionalLimbItem(player, cap, ModItems.ANCHORED_HEAVY_FOOT.get(), false);
        int turbineFeet = countFunctionalLimbItem(player, cap, ModItems.FLUID_TURBINE_FOOT.get(), true);

        double stepBonus = leapLegs <= 0 ? 0.0 : (leapLegs >= 2 ? 0.65 : 0.55);
        double speedBonus = leapLegs <= 0 ? 0.0 : (0.08 * leapLegs * (1.0 + 0.40 * rStress));
        double kbResist = anchorFeet <= 0 ? 0.0 : Math.min(1.0, 0.45 * anchorFeet * (1.0 + 0.20 * gMod));
        double swimBonus = turbineFeet <= 0 ? 0.0 : (0.45 * turbineFeet * (1.0 + 0.45 * rStress));

        updateAttr(player, ForgeMod.STEP_HEIGHT_ADDITION.get(), LEAP_STEP_UUID,
                "lsobodymod.pneumatic_leap_step", stepBonus, AttributeModifier.Operation.ADDITION);
        updateAttr(player, Attributes.MOVEMENT_SPEED, LEAP_SPEED_UUID,
                "lsobodymod.pneumatic_leap_speed", speedBonus, AttributeModifier.Operation.MULTIPLY_TOTAL);
        updateAttr(player, Attributes.KNOCKBACK_RESISTANCE, ANCHOR_KB_UUID,
                "lsobodymod.anchored_foot_kb", kbResist, AttributeModifier.Operation.ADDITION);
        updateAttr(player, ForgeMod.SWIM_SPEED.get(), TURBINE_SWIM_UUID,
                "lsobodymod.turbine_foot_swim", swimBonus, AttributeModifier.Operation.MULTIPLY_TOTAL);

        boolean dirty = false;

        // 2. Shoulder Exhaust Vent passive heat bleed-off
        int vents = countActiveShoulderExhaustVents(cap);
        if (vents > 0 && cap.getFuelBurnTicks() > 80) {
            cap.setFuelBurnTicks(Math.max(80, cap.getFuelBurnTicks() - 15 * vents));
            dirty = true;
        }

        // 3. Flywheel Accumulator surplus-SU kinetic charging in BACK
        OrganMountState backMount = cap.getOrganMount(InterfaceSlot.BACK);
        if (backMount.isActive() && backMount.getOrganStack().is(ModItems.FLYWHEEL_ACCUMULATOR.get())) {
            float targetMax = GrowthFormulaHelper.computeScaledCapacity(120.0f, 0.50f, 0.60f, cap, availSU, upkeepSU);
            if (Math.abs(backMount.getMaxLocalEnergy() - targetMax) > 0.5f) {
                backMount.setMaxLocalEnergy(targetMax);
                dirty = true;
            }
            float surplus = availSU - upkeepSU;
            if (surplus > 0.0f && backMount.getLocalEnergy() < backMount.getMaxLocalEnergy()) {
                float gain = Math.min(18.0f, Math.max(2.0f, surplus / 24.0f));
                backMount.setLocalEnergy(backMount.getLocalEnergy() + gain);
                dirty = true;
            }
        }

        if (dirty) {
            cap.markDirty();
        }
    }

    @SubscribeEvent
    public static void onLivingFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        int anchorCount = countFunctionalLimbItem(player, cap, ModItems.ANCHORED_HEAVY_FOOT.get(), false);
        if (anchorCount <= 0) {
            return;
        }

        float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
        float mult = (anchorCount >= 2 ? 0.25f : 0.55f) / (1.0f + 0.35f * gMod);
        if (player.isShiftKeyDown()) {
            mult *= 0.25f;
            if (event.getDistance() >= 4.0f && player instanceof ServerPlayer serverPlayer
                    && PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f) {
                float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
                float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
                PowerAndCoreLogic.consumePower(cap, null, 4.0f);
                float slamDmg = GrowthFormulaHelper.computeEffectiveDamage(
                        3.0f + 0.4f * Math.min(20.0f, event.getDistance()),
                        0.35f, 0.40f, cap, player, availSU, upkeepSU
                );
                ServerLevel level = serverPlayer.serverLevel();
                AABB area = player.getBoundingBox().inflate(3.5, 1.5, 3.5);
                for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area,
                        e -> e != player && e.isAlive() && !player.isAlliedTo(e))) {
                    mob.hurt(player.damageSources().playerAttack(player), slamDmg);
                    Vec3 away = mob.position().subtract(player.position());
                    double dist = Math.max(0.2, away.horizontalDistance());
                    mob.setDeltaMovement(mob.getDeltaMovement().add(away.x / dist * 0.75, 0.32, away.z / dist * 0.75));
                    mob.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.1, player.getZ(),
                        3, 0.8, 0.1, 0.8, 0.02);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 0.75f);
            }
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * Math.max(0.02f, mult));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurtDefensive(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        float amount = event.getAmount();
        if (!Float.isFinite(amount) || amount <= 0.0f) {
            return;
        }
        boolean isLethalOrBurst = amount >= player.getHealth()
                || amount >= Math.max(8.0f, player.getMaxHealth() * 0.60f);
        if (!isLethalOrBurst) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_SHOULDER, InterfaceSlot.RIGHT_SHOULDER}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive() || !mount.getOrganStack().is(ModItems.SHEAR_BUFFER_PIN.get())) {
                continue;
            }
            if (!PowerAndCoreLogic.isOrganPowered(cap, slot)) {
                continue;
            }

            // Snap and consume Shear Buffer Pin to save player's life
            mount.setOrganStack(ItemStack.EMPTY);
            mount.setMaxLocalEnergy(0.0f);
            mount.setLocalEnergy(0.0f);
            mount.setActive(false);

            float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
            float reduction = Math.min(0.95f, 0.80f + 0.15f * gMod);
            float reduced = amount * (1.0f - reduction);
            float safeCap = Math.max(0.0f, player.getHealth() - 2.0f);
            event.setAmount(Math.min(reduced, safeCap));

            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 1, false, false, true));
            player.serverLevel().sendParticles(ParticleTypes.CRIT,
                    player.getX(), player.getY() + 1.2, player.getZ(),
                    18, 0.4, 0.4, 0.4, 0.15);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0f, 0.75f);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ANVIL_BREAK, SoundSource.PLAYERS, 0.65f, 1.2f);
            player.displayClientMessage(Component.translatable("message.lsobodymod.shear_pin_snapped"), true);
            PlayerLimbsMenu.syncCapability(player, cap);
            return;
        }
    }

    @SubscribeEvent
    public static void onLivingHurtOffensive(LivingHurtEvent event) {
        if (BONUS_PROC_GUARD.get()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target == null || target == player || !target.isAlive() || player.isAlliedTo(target)) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean isDirectMelee = event.getSource().getDirectEntity() == player;
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
        ServerLevel level = player.serverLevel();
        boolean dirty = false;

        BONUS_PROC_GUARD.set(true);
        try {
            // 1. Flywheel Accumulator (BACK): dump stored kinetic energy on melee hit
            if (isDirectMelee) {
                OrganMountState backMount = cap.getOrganMount(InterfaceSlot.BACK);
                if (backMount.isActive()
                        && backMount.getOrganStack().is(ModItems.FLYWHEEL_ACCUMULATOR.get())
                        && backMount.getLocalEnergy() >= 25.0f) {
                    float stored = backMount.getLocalEnergy();
                    float maxE = Math.max(1.0f, backMount.getMaxLocalEnergy());
                    float ratio = Math.min(1.0f, stored / maxE);
                    backMount.setLocalEnergy(0.0f);
                    dirty = true;

                    float bonusDmg = GrowthFormulaHelper.computeEffectiveDamage(
                            3.5f + 7.5f * ratio, 0.55f, 0.60f, cap, player, availSU, upkeepSU);
                    event.setAmount(event.getAmount() + bonusDmg);

                    AABB shockBox = target.getBoundingBox().inflate(3.0, 1.5, 3.0);
                    for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, shockBox,
                            e -> e != player && e != target && e.isAlive() && !player.isAlliedTo(e))) {
                        nearby.hurt(player.damageSources().playerAttack(player), bonusDmg * 0.45f);
                        Vec3 away = nearby.position().subtract(target.position());
                        double d = Math.max(0.2, away.horizontalDistance());
                        nearby.setDeltaMovement(nearby.getDeltaMovement().add(away.x / d * 0.65, 0.25, away.z / d * 0.65));
                        nearby.hurtMarked = true;
                    }
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK,
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            2, 0.3, 0.2, 0.3, 0.0);
                    level.sendParticles(ParticleTypes.CRIT,
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            14, 0.5, 0.4, 0.5, 0.2);
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.35f);
                }
            }

            // 2. Shoulder Rivet Gun (LEFT_SHOULDER / RIGHT_SHOULDER): auto-fire scorching rivets on direct melee attack
            long now = level.getGameTime();
            Long lastRivet = LAST_RIVET_GUN_TICK.get(player.getUUID());
            if (isDirectMelee && (lastRivet == null || now - lastRivet >= RIVET_GUN_COOLDOWN_TICKS)) {
                boolean firedRivet = false;
                for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_SHOULDER, InterfaceSlot.RIGHT_SHOULDER}) {
                    OrganMountState mount = cap.getOrganMount(slot);
                    if (!mount.isActive() || !mount.getOrganStack().is(ModItems.SHOULDER_RIVET_GUN.get())) {
                        continue;
                    }
                    if (availSU < 256.0f) {
                        continue;
                    }
                    boolean paid = PowerAndCoreLogic.consumePower(cap, slot.parentArmSlot(), 3.0f);
                    if (!paid && cap.getAirBuffer() >= 3.0f) {
                        cap.setAirBuffer(cap.getAirBuffer() - 3.0f);
                        paid = true;
                    }
                    if (!paid) {
                        continue;
                    }
                    float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, slot.parentArmSlot()));
                    float rivetDmg = GrowthFormulaHelper.computeEffectiveDamage(
                            2.2f * conduction, 0.45f, 0.65f, cap, player, availSU, upkeepSU);
                    event.setAmount(event.getAmount() + rivetDmg);
                    target.setSecondsOnFire(3);
                    firedRivet = true;
                    dirty = true;
                }
                if (firedRivet) {
                    LAST_RIVET_GUN_TICK.put(player.getUUID(), now);
                    level.sendParticles(ParticleTypes.CRIT,
                            target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                            8, 0.25, 0.25, 0.25, 0.12);
                    level.sendParticles(ParticleTypes.FLAME,
                            target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                            5, 0.2, 0.2, 0.2, 0.05);
                    level.playSound(null, player.getX(), player.getY() + 1.3, player.getZ(),
                            SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.55f, 1.55f);
                }
            }

            // 3. Slag Spitter Sac (LEFT_ABDOMEN / RIGHT_ABDOMEN): heat-scaled melee fire & molten slag splash
            if (isDirectMelee && cap.getFuelBurnTicks() > 0) {
                boolean hasSlagSac = false;
                for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
                    OrganMountState mount = cap.getOrganMount(slot);
                    if (mount.isActive() && mount.getOrganStack().is(ModItems.SLAG_SPITTER_SAC.get())) {
                        hasSlagSac = true;
                        break;
                    }
                }
                if (hasSlagSac) {
                    float heatFactor = Math.min(1.0f, cap.getFuelBurnTicks() / 400.0f);
                    cap.setFuelBurnTicks(Math.max(0, cap.getFuelBurnTicks() - 15));
                    dirty = true;

                    float slagDmg = GrowthFormulaHelper.computeEffectiveDamage(
                            1.5f + 4.5f * heatFactor, 0.40f, 0.45f, cap, player, availSU, upkeepSU);
                    event.setAmount(event.getAmount() + slagDmg);
                    int fireSecs = Math.max(2, Math.round(2.0f + 4.0f * heatFactor));
                    target.setSecondsOnFire(fireSecs);

                    AABB splashBox = target.getBoundingBox().inflate(2.8, 1.2, 2.8);
                    for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, splashBox,
                            e -> e != player && e != target && e.isAlive() && !player.isAlliedTo(e))) {
                        nearby.hurt(player.damageSources().inFire(), slagDmg * 0.50f);
                        nearby.setSecondsOnFire(Math.max(2, fireSecs - 1));
                    }
                    level.sendParticles(ParticleTypes.LAVA,
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            8, 0.4, 0.3, 0.4, 0.08);
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.45f, 1.15f);
                }
            }

            // 4. Waterjet Nozzle (LEFT_FOREARM / RIGHT_FOREARM): melee fluid injection / flame / water cutter
            if (isDirectMelee) {
                for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_FOREARM, InterfaceSlot.RIGHT_FOREARM}) {
                    OrganMountState mount = cap.getOrganMount(slot);
                    if (!mount.isActive() || !mount.getOrganStack().is(ModItems.WATERJET_NOZZLE.get())) {
                        continue;
                    }
                    FluidStack fluid = FluidSacHandler.getImplantedFluid(cap);
                    if (fluid.isEmpty() || fluid.getAmount() < 40) {
                        continue;
                    }
                    float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, slot.parentArmSlot()));
                    if (FluidSacHandler.isPotionFluid(fluid) && fluid.getAmount() >= 50) {
                        List<MobEffectInstance> effects = PotionUtils.getAllEffects(fluid.getTag());
                        boolean appliedHarmful = false;
                        float durScale = (1.0f + 0.30f * gMod) * conduction;
                        for (MobEffectInstance eff : effects) {
                            if (!eff.getEffect().isBeneficial()) {
                                if (eff.getEffect().isInstantenous()) {
                                    eff.getEffect().applyInstantenousEffect(player, player, target, eff.getAmplifier(), 1.0);
                                } else {
                                    int dur = Math.max(20, Math.round(eff.getDuration() * durScale));
                                    target.addEffect(new MobEffectInstance(
                                            eff.getEffect(), dur, eff.getAmplifier(),
                                            eff.isAmbient(), eff.isVisible(), eff.showIcon()));
                                }
                                appliedHarmful = true;
                            }
                        }
                        if (appliedHarmful) {
                            FluidSacHandler.drainImplanted(cap, 50, true);
                            level.sendParticles(ParticleTypes.SPLASH,
                                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                    8, 0.3, 0.3, 0.3, 0.05);
                            dirty = true;
                        }
                    } else if (FuelHelper.isCombustibleFluid(fluid)) {
                        FluidSacHandler.drainImplanted(cap, 40, true);
                        float jetFireDmg = GrowthFormulaHelper.computeEffectiveDamage(
                                3.0f * conduction, 0.45f, 0.50f, cap, player, availSU, upkeepSU);
                        event.setAmount(event.getAmount() + jetFireDmg);
                        target.setSecondsOnFire(5);
                        level.sendParticles(ParticleTypes.FLAME,
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                10, 0.3, 0.3, 0.3, 0.06);
                        dirty = true;
                    } else if (FluidSacHandler.isPlainWater(fluid)) {
                        FluidSacHandler.drainImplanted(cap, 40, true);
                        float waterDmg = GrowthFormulaHelper.computeEffectiveDamage(
                                2.0f * conduction, 0.35f, 0.45f, cap, player, availSU, upkeepSU);
                        event.setAmount(event.getAmount() + waterDmg);
                        Vec3 push = player.getLookAngle().normalize().scale(0.45 * conduction);
                        target.setDeltaMovement(target.getDeltaMovement().add(push.x, 0.15, push.z));
                        target.hurtMarked = true;
                        level.sendParticles(ParticleTypes.SPLASH,
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                10, 0.3, 0.3, 0.3, 0.08);
                        dirty = true;
                    }
                    break;
                }
            }
        } finally {
            BONUS_PROC_GUARD.set(false);
        }

        if (dirty) {
            PlayerLimbsMenu.syncCapability(player, cap);
        }
    }

    private static void updateAttr(Player player,
                                   Attribute attribute,
                                   UUID uuid,
                                   String name,
                                   double value,
                                   AttributeModifier.Operation op) {
        if (attribute == null) {
            return;
        }
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        double safe = Double.isFinite(value) ? value : 0.0;
        AttributeModifier existing = instance.getModifier(uuid);
        if (Math.abs(safe) < 1e-4) {
            if (existing != null) {
                instance.removeModifier(uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - safe) < 1e-4 && existing.getOperation() == op) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(uuid);
        }
        instance.addTransientModifier(new AttributeModifier(uuid, name, safe, op));
    }
}
