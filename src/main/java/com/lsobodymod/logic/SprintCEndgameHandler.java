package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.goety.GoetySoulBridge;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side handler for Sprint C endgame electric &amp; Goety soul-electric components:
 * <ul>
 *     <li>{@code electric_exoskeleton_leg}: FE speed + step height, sprint hunger immunity, run/jump kinetic FE recovery</li>
 *     <li>{@code forearm_tesla_coil}: reactive 3.2-block shock + paralysis on hit, inventory FE item trickle charging</li>
 *     <li>{@code soul_electric_sub_core} + {@code soul_overload_capacitor}: kill Soul-to-FE surge &amp; Soul-Electric Arc Nova</li>
 *     <li>{@code tactical_scanner_visor}: darkness auto night-vision (client outline highlighting handled client-side)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SprintCEndgameHandler {
    private static final UUID EXO_LEG_SPEED_UUID = UUID.fromString("f6a7b8c9-6666-4000-8000-000000000001");
    private static final UUID EXO_LEG_STEP_UUID = UUID.fromString("f6a7b8c9-6666-4000-8000-000000000002");

    private static final long TESLA_SHOCK_COOLDOWN_TICKS = 20L;
    private static final Map<UUID, Long> LAST_TESLA_SHOCK_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> TESLA_GUARD = ThreadLocal.withInitial(() -> false);

    private SprintCEndgameHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            LAST_TESLA_SHOCK_TICK.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        // Keep sprint hunger-free every 5 ticks when Electric Exoskeleton Leg is active & FE-powered
        if (player.tickCount % 5 == 0 && player.isSprinting() && cap.getFeBuffer() >= 10) {
            int exoLegs = SprintBLimbOrganHandler.countFunctionalLimbItem(
                    player, cap, ModItems.ELECTRIC_EXOSKELETON_LEG.get(), false);
            if (exoLegs > 0) {
                FoodData food = player.getFoodData();
                food.setExhaustion(Math.max(0.0f, food.getExhaustionLevel() - 0.55f));
            }
        }

        if (player.tickCount % 20 != 0) {
            return;
        }

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float rStress = GrowthFormulaHelper.getSurplusStressFactor(availSU, upkeepSU);
        boolean crawling = LimbMobilityHandler.mustCrawl(player);
        boolean dirty = false;

        // 1. Electric Exoskeleton Leg: FE-driven speed + step height + running kinetic FE recovery
        int exoLegs = crawling ? 0 : SprintBLimbOrganHandler.countFunctionalLimbItem(
                player, cap, ModItems.ELECTRIC_EXOSKELETON_LEG.get(), false);
        boolean exoPowered = exoLegs > 0 && cap.getFeBuffer() >= 10;

        double speedBonus = exoPowered ? (0.14 * exoLegs * (1.0 + 0.45 * rStress)) : 0.0;
        double stepBonus = exoPowered ? 0.55 : 0.0;
        updateAttr(player, Attributes.MOVEMENT_SPEED, EXO_LEG_SPEED_UUID,
                "lsobodymod.exo_leg_speed", speedBonus, AttributeModifier.Operation.MULTIPLY_TOTAL);
        updateAttr(player, ForgeMod.STEP_HEIGHT_ADDITION.get(), EXO_LEG_STEP_UUID,
                "lsobodymod.exo_leg_step", stepBonus, AttributeModifier.Operation.ADDITION);

        if (exoLegs > 0 && cap.getMaxFeBuffer() > 0) {
            Vec3 dm = player.getDeltaMovement();
            boolean movingFast = player.isSprinting() || (dm.x * dm.x + dm.z * dm.z) > 0.015;
            if (movingFast) {
                int recovery = Math.round(GrowthFormulaHelper.computeScaledEffect(
                        8.0f * exoLegs, 0.35f, 0.30f, cap, availSU, upkeepSU));
                if (cap.getFeBuffer() < cap.getMaxFeBuffer()) {
                    cap.setFeBuffer(cap.getFeBuffer() + recovery);
                    dirty = true;
                }
            }
            if (player.isSprinting() && cap.getFeBuffer() >= 2) {
                cap.setFeBuffer(cap.getFeBuffer() - 2);
                dirty = true;
            }
        }

        // 2. Forearm Tesla Coil: trickle-charge FE items in player inventory
        if (cap.getFeBuffer() > 100) {
            for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_FOREARM, InterfaceSlot.RIGHT_FOREARM}) {
                OrganMountState mount = cap.getOrganMount(slot);
                if (!mount.isActive() || !mount.getOrganStack().is(ModItems.FOREARM_TESLA_COIL.get())) {
                    continue;
                }
                float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, slot.parentArmSlot()));
                int budget = Math.min(cap.getFeBuffer() - 100,
                        Math.round(GrowthFormulaHelper.computeScaledEffect(120.0f * conduction, 0.40f, 0.40f, cap, availSU, upkeepSU)));
                if (budget <= 0) {
                    break;
                }
                int sent = trickleChargeInventoryFe(player, budget);
                if (sent > 0) {
                    cap.setFeBuffer(cap.getFeBuffer() - sent);
                    dirty = true;
                }
            }
        }

        // 3. Tactical Scanner Visor: auto night-vision in darkness (or when buff toggle active)
        OrganMountState eyeMount = cap.getOrganMount(InterfaceSlot.EYE);
        if (eyeMount.isActive()
                && eyeMount.getOrganStack().is(ModItems.TACTICAL_SCANNER_VISOR.get())
                && cap.getFeBuffer() >= 5) {
            int lightLevel = player.level().getMaxLocalRawBrightness(player.blockPosition().above());
            if (cap.isBuffToggleActive() || lightLevel <= 8) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, true, false, true));
                cap.setFeBuffer(cap.getFeBuffer() - 2);
                dirty = true;
            }
        }

        if (dirty) {
            cap.markDirty();
        }
    }

    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || cap.getMaxFeBuffer() <= 0 || cap.getFeBuffer() >= cap.getMaxFeBuffer()) {
            return;
        }
        int exoLegs = SprintBLimbOrganHandler.countFunctionalLimbItem(
                player, cap, ModItems.ELECTRIC_EXOSKELETON_LEG.get(), false);
        if (exoLegs <= 0) {
            return;
        }
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        int gain = Math.round(GrowthFormulaHelper.computeScaledEffect(
                15.0f * exoLegs, 0.35f, 0.30f, cap, availSU, upkeepSU));
        if (gain > 0) {
            cap.setFeBuffer(cap.getFeBuffer() + gain);
            cap.markDirty();
        }
    }

    @SubscribeEvent
    public static void onLivingHurtReactiveTesla(LivingHurtEvent event) {
        if (TESLA_GUARD.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || event.getAmount() <= 0.0f) {
            return;
        }
        long now = player.level().getGameTime();
        Long prev = LAST_TESLA_SHOCK_TICK.get(player.getUUID());
        if (prev != null && now >= prev && now - prev < TESLA_SHOCK_COOLDOWN_TICKS) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || cap.getFeBuffer() < 30) {
            return;
        }

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        ServerLevel level = player.serverLevel();
        boolean shockedAny = false;

        TESLA_GUARD.set(true);
        try {
            for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_FOREARM, InterfaceSlot.RIGHT_FOREARM}) {
                OrganMountState mount = cap.getOrganMount(slot);
                if (!mount.isActive() || !mount.getOrganStack().is(ModItems.FOREARM_TESLA_COIL.get())) {
                    continue;
                }
                if (cap.getFeBuffer() < 30) {
                    break;
                }
                AABB box = player.getBoundingBox().inflate(3.2, 2.0, 3.2);
                List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != player && e.isAlive() && !player.isAlliedTo(e));
                if (nearby.isEmpty()) {
                    continue;
                }

                cap.setFeBuffer(cap.getFeBuffer() - 30);
                float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, slot.parentArmSlot()));
                float shockDmg = GrowthFormulaHelper.computeEffectiveDamage(
                        4.0f * conduction, 0.45f, 0.55f, cap, player, availSU, upkeepSU);

                for (LivingEntity enemy : nearby) {
                    enemy.hurt(player.damageSources().magic(), shockDmg);
                    enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 3, false, true, true));
                    enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0, false, true, true));
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            enemy.getX(), enemy.getY() + enemy.getBbHeight() * 0.5, enemy.getZ(),
                            10, 0.35, 0.35, 0.35, 0.14);
                }
                shockedAny = true;
            }
        } finally {
            TESLA_GUARD.set(false);
        }

        if (shockedAny) {
            LAST_TESLA_SHOCK_TICK.put(player.getUUID(), now);
            level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.35f, 1.65f);
            PlayerLimbsMenu.syncCapability(player, cap);
        }
    }

    @SubscribeEvent
    public static void onLivingDeathSoulNova(LivingDeathEvent event) {
        if (TESLA_GUARD.get()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim == null || victim == player) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean hasSoulSubCore = false;
        boolean hasSoulCapacitor = false;
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive()) {
                continue;
            }
            if (mount.getOrganStack().is(ModItems.SOUL_ELECTRIC_SUB_CORE.get())) {
                hasSoulSubCore = true;
            } else if (mount.getOrganStack().is(ModItems.SOUL_OVERLOAD_CAPACITOR.get())) {
                hasSoulCapacitor = true;
            }
        }

        if (!hasSoulSubCore) {
            return;
        }

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);

        // Convert kill souls -> FE only when FE buffer actually has room (never waste souls when full or maxFe == 0).
        if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() < cap.getMaxFeBuffer()) {
            int spentSouls = GoetySoulBridge.isGoetyLoaded() ? GoetySoulBridge.consumeSoulsNoDiscount(player, 5) : 0;
            float surgeBase = GoetySoulBridge.isGoetyLoaded()
                    ? (spentSouls > 0 ? (120.0f + spentSouls * 35.0f) : 0.0f)
                    : 80.0f;
            int feGain = surgeBase > 0.0f
                    ? Math.round(GrowthFormulaHelper.computeScaledEffect(surgeBase, 0.45f, 0.40f, cap, availSU, upkeepSU))
                    : 0;
            if (feGain > 0) {
                cap.setFeBuffer(cap.getFeBuffer() + feGain);
            }
        }

        // Synergy with Soul Overload Capacitor: detonate Soul-Electric Arc Nova (costs 120 FE)
        if (hasSoulCapacitor && cap.getFeBuffer() >= 120) {
            cap.setFeBuffer(cap.getFeBuffer() - 120);
            ServerLevel level = player.serverLevel();
            float novaRadius = GrowthFormulaHelper.computeScaledEffect(4.5f, 0.25f, 0.25f, cap, availSU, upkeepSU);
            float novaDmg = GrowthFormulaHelper.computeEffectiveDamage(
                    6.5f, 0.55f, 0.65f, cap, player, availSU, upkeepSU);

            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    26, novaRadius * 0.45, 0.5, novaRadius * 0.45, 0.08);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    28, novaRadius * 0.45, 0.6, novaRadius * 0.45, 0.16);
            level.sendParticles(ParticleTypes.SCULK_SOUL,
                    victim.getX(), victim.getY() + 0.8, victim.getZ(),
                    10, 0.4, 0.4, 0.4, 0.08);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.9f, 1.15f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.45f, 1.4f);

            AABB box = player.getBoundingBox().inflate(novaRadius, 2.5, novaRadius);
            List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != player && e != victim && e.isAlive() && !player.isAlliedTo(e));

            TESLA_GUARD.set(true);
            try {
                for (LivingEntity enemy : victims) {
                    enemy.hurt(player.damageSources().magic(), novaDmg);
                    enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 2, false, true, true));
                }
            } finally {
                TESLA_GUARD.set(false);
            }
        }

        PlayerLimbsMenu.syncCapability(player, cap);
    }

    private static int trickleChargeInventoryFe(ServerPlayer player, int maxBudget) {
        int remaining = maxBudget;
        int totalSent = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            IEnergyStorage storage = stack.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
            if (storage != null && storage.canReceive()) {
                int accepted = storage.receiveEnergy(remaining, false);
                if (accepted > 0) {
                    totalSent += accepted;
                    remaining -= accepted;
                }
            }
        }
        return totalSent;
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
