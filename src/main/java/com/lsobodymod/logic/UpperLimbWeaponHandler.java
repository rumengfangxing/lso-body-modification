package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles Sprint B Batch 3 (and reusable future Sprint C / Bio) upper-limb mechanics:
 * <ul>
 *     <li>{@code telescopic_mech_hand}: dynamic block &amp; entity reach extension + micro SU/air cost</li>
 *     <li>{@link IAlienHandWeapon} melee hit dispatch with recursion protection</li>
 *     <li>Server-side mechanical bleed DOT ticked via {@link LivingEvent.LivingTickEvent}</li>
 *     <li>Terrain-safe {@code pneumatic_grenade_hand} concussive/shrapnel impact handler</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class UpperLimbWeaponHandler {
    public static final String TAG_PNEUMATIC_GRENADE = "lsobodymod_pneumatic_grenade";
    public static final String TAG_GRENADE_DAMAGE = "lsobodymod_grenade_dmg";
    public static final String TAG_GRENADE_RADIUS = "lsobodymod_grenade_radius";

    private static final String TAG_BLEED_TICKS = "lsobodymod_bleed_ticks";
    private static final String TAG_BLEED_DMG = "lsobodymod_bleed_dmg";

    private static final UUID TELESCOPIC_BLOCK_REACH_UUID = UUID.fromString("d4e5f6a7-4444-4000-8000-000000000001");
    private static final UUID TELESCOPIC_ENTITY_REACH_UUID = UUID.fromString("d4e5f6a7-4444-4000-8000-000000000002");

    private static final long ALIEN_MELEE_THROTTLE_TICKS = 6L;
    private static final Map<UUID, Long> LAST_ALIEN_MELEE_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> MELEE_DISPATCH_GUARD = ThreadLocal.withInitial(() -> false);
    private static final UUID PILE_BUNKER_ARMOR_SHRED_UUID = UUID.fromString("c3d4e5f6-3333-4000-8000-000000000001");
    private static final Map<UUID, Long> ARMOR_SHRED_EXPIRY = new ConcurrentHashMap<>();

    private UpperLimbWeaponHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            LAST_ALIEN_MELEE_TICK.remove(event.getEntity().getUUID());
        }
    }

    public static void applyBleed(LivingEntity target, float damagePerTick, int durationTicks) {
        if (target == null || target.level().isClientSide() || !target.isAlive() || durationTicks <= 0 || damagePerTick <= 0.0f) {
            return;
        }
        CompoundTag data = target.getPersistentData();
        int curTicks = data.getInt(TAG_BLEED_TICKS);
        float curDmg = data.getFloat(TAG_BLEED_DMG);
        data.putInt(TAG_BLEED_TICKS, Math.max(curTicks, durationTicks));
        data.putFloat(TAG_BLEED_DMG, Math.max(curDmg, Math.min(12.0f, damagePerTick)));
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || entity.tickCount % 20 != 0) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        int bleedTicks = data.getInt(TAG_BLEED_TICKS);
        if (bleedTicks <= 0) {
            return;
        }
        float bleedDmg = data.getFloat(TAG_BLEED_DMG);
        int nextTicks = Math.max(0, bleedTicks - 20);
        if (nextTicks <= 0) {
            data.remove(TAG_BLEED_TICKS);
            data.remove(TAG_BLEED_DMG);
        } else {
            data.putInt(TAG_BLEED_TICKS, nextTicks);
        }
        if (bleedDmg > 0.0f && entity.level() instanceof ServerLevel serverLevel) {
            entity.hurt(entity.damageSources().generic(), bleedDmg);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                    5, 0.25, 0.25, 0.25, 0.06);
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

        int telescopicCount = 0;
        float totalConduction = 0.0f;
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);

        for (ProstheticSlot slot : new ProstheticSlot[]{ProstheticSlot.LEFT_HAND, ProstheticSlot.RIGHT_HAND}) {
            ProstheticSlot armSlot = slot == ProstheticSlot.LEFT_HAND ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            LimbState arm = cap.getLimbState(armSlot);
            if (arm.isAmputated() || (arm.getTrackType() == LimbTrackType.MECH_PROSTHETIC && arm.getStructuralDurability() <= 0.0f)) {
                continue;
            }
            LimbState hand = cap.getLimbState(slot);
            if (hand.isAmputated() || hand.getTrackType() != LimbTrackType.MECH_PROSTHETIC || hand.getStructuralDurability() <= 0.0f) {
                continue;
            }
            if (!hand.getProstheticStack().is(ModItems.TELESCOPIC_MECH_HAND.get())) {
                continue;
            }
            if (availSU <= 0.0f && !PowerAndCoreLogic.isLimbPowered(cap, slot)) {
                continue;
            }
            telescopicCount++;
            totalConduction += Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, slot));
        }

        double blockBonus = 0.0;
        double entityBonus = 0.0;
        if (telescopicCount > 0) {
            float avgConduction = totalConduction / telescopicCount;
            float baseReach = GrowthFormulaHelper.computeScaledEffect(1.75f, 0.35f, 0.40f, cap, availSU, upkeepSU);
            blockBonus = Math.min(5.0, baseReach * avgConduction * (telescopicCount >= 2 ? 1.35 : 1.0));
            entityBonus = blockBonus * 0.5;
        }

        updateAttr(player, ForgeMod.BLOCK_REACH.get(), TELESCOPIC_BLOCK_REACH_UUID,
                "lsobodymod.telescopic_block_reach", blockBonus, AttributeModifier.Operation.ADDITION);
        updateAttr(player, ForgeMod.ENTITY_REACH.get(), TELESCOPIC_ENTITY_REACH_UUID,
                "lsobodymod.telescopic_entity_reach", entityBonus, AttributeModifier.Operation.ADDITION);
    }

    @SubscribeEvent
    public static void onRightClickBlockDrain(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            drainExtendedReachCost(player, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onBlockBreakDrain(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            drainExtendedReachCost(player, event.getPos());
        }
    }

    private static void drainExtendedReachCost(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null) {
            return;
        }
        if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= 21.0) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }
        for (ProstheticSlot slot : new ProstheticSlot[]{ProstheticSlot.LEFT_HAND, ProstheticSlot.RIGHT_HAND}) {
            LimbState hand = cap.getLimbState(slot);
            if (!hand.isAmputated()
                    && hand.getTrackType() == LimbTrackType.MECH_PROSTHETIC
                    && hand.getStructuralDurability() > 0.0f
                    && hand.getProstheticStack().is(ModItems.TELESCOPIC_MECH_HAND.get())) {
                if (cap.getAirBuffer() >= 0.5f) {
                    PowerAndCoreLogic.consumeAirShield(cap, 0.5f);
                } else {
                    PowerAndCoreLogic.consumePower(cap, slot, 0.8f);
                }
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurtAlienMelee(LivingHurtEvent event) {
        if (MELEE_DISPATCH_GUARD.get()) {
            return;
        }
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target == null || target == player || !target.isAlive() || player.isAlliedTo(target)) {
            return;
        }

        long now = player.level().getGameTime();
        Long prev = LAST_ALIEN_MELEE_TICK.get(player.getUUID());
        if (prev != null && now >= prev && now - prev < ALIEN_MELEE_THROTTLE_TICKS) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        boolean mainIsBoundAlien = BoundAlienHandItem.isBoundAlienHand(mainHand);
        boolean offIsBoundAlien = BoundAlienHandItem.isBoundAlienHand(offHand);
        if (ModList.get().isLoaded("bettercombat") && !mainIsBoundAlien && !offIsBoundAlien) {
            return;
        }
        ProstheticSlot preferredSlot = null;
        ItemStack tagSource = mainIsBoundAlien ? mainHand : (offIsBoundAlien ? offHand : ItemStack.EMPTY);
        if (!tagSource.isEmpty() && tagSource.hasTag() && tagSource.getTag() != null) {
            String side = tagSource.getTag().getString(BoundAlienHandItem.TAG_SOURCE_SIDE);
            if ("LEFT".equalsIgnoreCase(side)) {
                preferredSlot = ProstheticSlot.LEFT_HAND;
            } else if ("RIGHT".equalsIgnoreCase(side)) {
                preferredSlot = ProstheticSlot.RIGHT_HAND;
            }
        }
        ProstheticSlot[] candidateSlots = preferredSlot != null
                ? new ProstheticSlot[]{preferredSlot}
                : new ProstheticSlot[]{ProstheticSlot.RIGHT_HAND, ProstheticSlot.LEFT_HAND};

        MELEE_DISPATCH_GUARD.set(true);
        try {
            for (ProstheticSlot slot : candidateSlots) {
                ProstheticSlot armSlot = slot == ProstheticSlot.LEFT_HAND ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
                LimbState arm = cap.getLimbState(armSlot);
                if (arm.isAmputated() || (arm.getTrackType() == LimbTrackType.MECH_PROSTHETIC && arm.getStructuralDurability() <= 0.0f)) {
                    continue;
                }
                LimbState hand = cap.getLimbState(slot);
                if (hand.isAmputated()) {
                    continue;
                }
                if (hand.getTrackType() == LimbTrackType.MECH_PROSTHETIC && hand.getStructuralDurability() <= 0.0f) {
                    continue;
                }
                ItemStack prostheticStack = hand.getProstheticStack();
                if (prostheticStack.getItem() instanceof IAlienHandWeapon weapon) {
                    LAST_ALIEN_MELEE_TICK.put(player.getUUID(), now);
                    weapon.onAlienMeleeHit(player, target, cap, slot, prostheticStack, event);
                    return;
                }
            }
        } finally {
            MELEE_DISPATCH_GUARD.set(false);
        }
    }

    /**
     * Applies a timed transient armor-shred modifier (e.g. from Pile Bunker Fist) that expires automatically.
     */
    public static void applyTimedArmorShred(LivingEntity target, double delta, long durationTicks) {
        if (target == null || target.level().isClientSide() || durationTicks <= 0L) {
            return;
        }
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor == null) {
            return;
        }
        if (armor.getModifier(PILE_BUNKER_ARMOR_SHRED_UUID) != null) {
            armor.removeModifier(PILE_BUNKER_ARMOR_SHRED_UUID);
        }
        armor.addTransientModifier(new AttributeModifier(
                PILE_BUNKER_ARMOR_SHRED_UUID, "lsobodymod.pile_bunker_armor_shred", delta, AttributeModifier.Operation.ADDITION
        ));
        ARMOR_SHRED_EXPIRY.put(target.getUUID(), target.level().getGameTime() + durationTicks);
    }

    @SubscribeEvent
    public static void onLivingTickArmorShredCleanup(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || ARMOR_SHRED_EXPIRY.isEmpty()) {
            return;
        }
        long now = entity.level().getGameTime();
        if (entity.tickCount % 200 == 0 && ARMOR_SHRED_EXPIRY.size() > 64) {
            ARMOR_SHRED_EXPIRY.entrySet().removeIf(e -> now >= e.getValue() + 200L);
        }
        Long expiry = ARMOR_SHRED_EXPIRY.get(entity.getUUID());
        if (expiry != null && now >= expiry) {
            ARMOR_SHRED_EXPIRY.remove(entity.getUUID());
            AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
            if (armor != null && armor.getModifier(PILE_BUNKER_ARMOR_SHRED_UUID) != null) {
                armor.removeModifier(PILE_BUNKER_ARMOR_SHRED_UUID);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeathArmorShredCleanup(LivingDeathEvent event) {
        if (event.getEntity() != null) {
            ARMOR_SHRED_EXPIRY.remove(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile == null || projectile.level().isClientSide()) {
            return;
        }
        CompoundTag data = projectile.getPersistentData();
        if (!data.getBoolean(TAG_PNEUMATIC_GRENADE)) {
            return;
        }

        event.setCanceled(true);
        ServerLevel level = (ServerLevel) projectile.level();
        Vec3 hitPos = event.getRayTraceResult() != null ? event.getRayTraceResult().getLocation() : projectile.position();
        float dmg = Math.max(2.0f, data.getFloat(TAG_GRENADE_DAMAGE));
        float radius = Math.max(2.0f, Math.min(7.0f, data.getFloat(TAG_GRENADE_RADIUS)));
        Entity owner = projectile.getOwner();

        // Terrain-safe concussive & shrapnel blast (zero block destruction)
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, hitPos.x, hitPos.y, hitPos.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y + 0.2, hitPos.z, 22, radius * 0.35, 0.4, radius * 0.35, 0.25);
        level.sendParticles(ParticleTypes.CLOUD, hitPos.x, hitPos.y + 0.2, hitPos.z, 14, radius * 0.3, 0.3, radius * 0.3, 0.08);
        level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9f, 1.15f);

        AABB blastBox = new AABB(hitPos, hitPos).inflate(radius);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, blastBox, LivingEntity::isAlive);
        for (LivingEntity victim : victims) {
            if (owner != null && (victim == owner || (owner instanceof Player p && p.isAlliedTo(victim)))) {
                continue;
            }
            double dist = victim.getBoundingBox().getCenter().distanceTo(hitPos);
            if (dist > radius + 0.6) {
                continue;
            }
            float falloff = (float) Math.max(0.35, 1.0 - 0.55 * (dist / Math.max(0.5, radius)));
            if (owner instanceof Player p) {
                victim.hurt(level.damageSources().explosion(projectile, p), dmg * falloff);
            } else {
                victim.hurt(level.damageSources().explosion(projectile, owner), dmg * falloff);
            }
            Vec3 away = victim.position().subtract(hitPos);
            double hDist = Math.max(0.2, away.horizontalDistance());
            victim.setDeltaMovement(victim.getDeltaMovement().add(away.x / hDist * (0.9 * falloff), 0.42 * falloff, away.z / hDist * (0.9 * falloff)));
            victim.hurtMarked = true;
        }

        projectile.discard();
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
