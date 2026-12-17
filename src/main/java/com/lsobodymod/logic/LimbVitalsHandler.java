package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.data.CraftedProstheticMaterialManager;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.registry.ModParticles;
import com.lsobodymod.registry.ModSounds;
import com.lsobodymod.registry.ModTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.IBodyDamageCapability;
import sfiomn.legendarysurvivaloverhaul.config.Config;
import sfiomn.legendarysurvivaloverhaul.util.CapabilityUtil;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dual-track limb vitals handler:
 * <ul>
 *     <li>Combat-lock timer (8s / 160 ticks) on {@link LivingDamageEvent}</li>
 *     <li>Star-mark (★) vanilla Absorption priority before LSO limb damage</li>
 *     <li>Mechanical limb structural durability routing, persistent shutdown &amp; malfunction penalties</li>
 *     <li>Crafted prosthetic dynamic durability rescaling &amp; armor/attack-speed attribute modifiers</li>
 *     <li>Biological prosthetic &amp; organ stability drain and rejection penalties</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LimbVitalsHandler {
    public static final int COMBAT_LOCK_TICKS = 160;
    private static final int PERSISTENT_PENALTY_TICKS = 40;
    private static final int RESTLESS_PENALTY_TICKS = 60;
    private static final float BIO_ZERO_HP_STABILITY_PENALTY = 15.0f;

    private static final UUID CRAFTED_ARMOR_UUID = UUID.fromString("a1b2c3d4-1111-4000-8000-000000000001");
    private static final UUID CRAFTED_ATTACK_SPEED_UUID = UUID.fromString("a1b2c3d4-1111-4000-8000-000000000002");

    private static final ThreadLocal<Boolean> EXEMPT_COMBAT_LOCK = ThreadLocal.withInitial(() -> false);
    private static final Map<UUID, AbsorptionSnapshot> PRE_HURT_ABSORPTION = new ConcurrentHashMap<>();

    private record AbsorptionSnapshot(long gameTime, float amount) {
    }

    private LimbVitalsHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurtCaptureAbsorption(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0.0f) {
            return;
        }
        float abs = player.getAbsorptionAmount();
        if (Float.isFinite(abs) && abs > 0.0f) {
            PRE_HURT_ABSORPTION.put(player.getUUID(), new AbsorptionSnapshot(player.level().getGameTime(), abs));
        } else {
            PRE_HURT_ABSORPTION.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            UUID id = event.getEntity().getUUID();
            PRE_HURT_ABSORPTION.remove(id);
            com.lsobodymod.network.GuiActionPacket.clearRateLimit(id);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDamage(LivingDamageEvent event) {
        if (EXEMPT_COMBAT_LOCK.get()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        if (!Float.isFinite(event.getAmount()) || event.getAmount() <= 0.0f) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            cap.setCombatLockTicks(COMBAT_LOCK_TICKS);
            cap.setCombatLockUntilGameTime(player.level().getGameTime() + COMBAT_LOCK_TICKS);
            cap.markDirty();
        });
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;
        if (player == null || player.level().isClientSide() || !player.isAlive() || player.tickCount % 20 != 0) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean dirty = false;
        boolean triggerBioRejectionDamage = false;
        float tremorThreshold = BioOrganHandler.getRejectionTremorThreshold(cap);

        if (player instanceof ServerPlayer serverPlayer) {
            PowerAndCoreLogic.tickMechCore(serverPlayer, cap);
        }

        if (syncCraftedProstheticStats(player, cap)) {
            dirty = true;
        }

        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            LimbTrackType track = limb.getTrackType();

            if (track == LimbTrackType.MECH_PROSTHETIC) {
                float maxDur = limb.getMaxStructuralDurability();
                float dur = limb.getStructuralDurability();
                if (dur <= 0.0f) {
                    applyMechanicalShutdownPenalties(player, slot, PERSISTENT_PENALTY_TICKS);
                } else if (maxDur > 0.0f && (dur / maxDur) < 0.25f) {
                    if (player.tickCount % 100 == 0 || player.getRandom().nextFloat() < 0.25f) {
                        applyMechanicalMalfunctionPenalties(player, slot, PERSISTENT_PENALTY_TICKS);
                        if (player.level() instanceof ServerLevel sl) {
                            sl.sendParticles(ModParticles.MECH_OVERLOAD_SPARK.get(),
                                    player.getX(), player.getY() + 1.1, player.getZ(),
                                    4, 0.3, 0.3, 0.3, 0.05);
                            sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                                    ModSounds.MECH_OVERLOAD_SPARK.get(), SoundSource.PLAYERS, 0.45f, 1.2f);
                        }
                    }
                }
            } else if (track == LimbTrackType.BIO_PROSTHETIC) {
                float stability = limb.getStability();
                if (stability < tremorThreshold) {
                    player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, RESTLESS_PENALTY_TICKS, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, RESTLESS_PENALTY_TICKS, 0, false, false, true));
                }
                if (stability < 20.0f) {
                    triggerBioRejectionDamage = true;
                }
            }
        }

        // Bi-directionally evaluate every mounted organ's active state so repaired/stabilized limbs
        // automatically re-enable their organs, and unstable bio organs trigger rejection.
        for (InterfaceSlot iface : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(iface);
            if (!mount.hasInterface() || !mount.hasOrgan()) {
                continue;
            }

            boolean isBioOrgan = mount.getOrganStack().is(ModTags.Items.ORGANS_BIO);
            if (isBioOrgan) {
                float localStability = mount.getLocalStability();
                if (localStability < tremorThreshold) {
                    player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, RESTLESS_PENALTY_TICKS, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, RESTLESS_PENALTY_TICKS, 0, false, false, true));
                }
                if (localStability < 20.0f) {
                    triggerBioRejectionDamage = true;
                }
            }

            boolean shouldBeActive = isOrganSlotConditionValid(cap, iface, mount, isBioOrgan);
            if (mount.isActive() != shouldBeActive) {
                mount.setActive(shouldBeActive);
                dirty = true;
            }
        }

        if (triggerBioRejectionDamage && player.tickCount % 60 == 0) {
            if (player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ModParticles.ALIEN_SPORE_DRIP.get(),
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        5, 0.3, 0.4, 0.3, 0.02);
                sl.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.BIO_ORGAN_PULSE.get(), SoundSource.PLAYERS, 0.6f, 1.0f);
            }
            EXEMPT_COMBAT_LOCK.set(true);
            try {
                player.hurt(player.damageSources().magic(), 1.0f);
            } finally {
                EXEMPT_COMBAT_LOCK.set(false);
            }
        }

        if (dirty) {
            cap.markDirty();
        }
    }

    /**
     * Synchronizes {@link Attributes#ARMOR} and {@link Attributes#ATTACK_SPEED} modifiers and
     * proportionally rescales {@code maxStructuralDurability} for equipped {@link CraftedProstheticItem}s.
     */
    public static boolean syncCraftedProstheticStats(Player player, IBodyModificationCapability cap) {
        if (player == null || cap == null) {
            return false;
        }
        boolean dirty = false;
        float mechCoreEff = PowerAndCoreLogic.getMechCoreEfficiency(cap);
        float rStress = PowerAndCoreLogic.getSurplusStressFactor(player, cap);
        double totalArmor = 0.0;
        double totalAttackSpeed = 0.0;

        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated() || limb.getTrackType() != LimbTrackType.MECH_PROSTHETIC) {
                continue;
            }
            ItemStack stack = limb.getProstheticStack();
            if (stack.getItem() instanceof CraftedProstheticItem) {
                CraftedProstheticMaterialManager.MaterialSpec mat =
                        CraftedProstheticMaterialManager.get(CraftedProstheticItem.getMaterialId(stack));
                if (mat == null) {
                    continue;
                }

                float targetMax = GrowthFormulaHelper.computeMaxDurability(
                        mat.baseDurability(), mat.kMod(), mat.kHp(), cap, player);
                float oldMax = limb.getMaxStructuralDurability();
                if (oldMax > 0.0f && Math.abs(targetMax - oldMax) > 0.05f) {
                    float ratio = Math.max(0.0f, Math.min(1.0f, limb.getStructuralDurability() / oldMax));
                    limb.setMaxStructuralDurability(targetMax);
                    limb.setStructuralDurability(targetMax * ratio);
                    dirty = true;
                }

                if (limb.getStructuralDurability() > 0.0f) {
                    float armor = mat.baseArmor() + mat.armorPerCoreEff() * mechCoreEff;
                    float atkSpeed = mat.attackSpeedBonus();
                    if (Float.isFinite(armor)) {
                        totalArmor += armor;
                    }
                    if (Float.isFinite(atkSpeed)) {
                        totalAttackSpeed += atkSpeed;
                    }
                }
            } else if (stack.getItem() instanceof IScaledMechProsthetic scaled) {
                float targetMax = GrowthFormulaHelper.computeMaxDurability(
                        scaled.getBaseDurability(stack), scaled.getKMod(stack), scaled.getKHp(stack), cap, player);
                float oldMax = limb.getMaxStructuralDurability();
                if (oldMax > 0.0f && Math.abs(targetMax - oldMax) > 0.05f) {
                    float ratio = Math.max(0.0f, Math.min(1.0f, limb.getStructuralDurability() / oldMax));
                    limb.setMaxStructuralDurability(targetMax);
                    limb.setStructuralDurability(targetMax * ratio);
                    dirty = true;
                }

                if (limb.getStructuralDurability() > 0.0f) {
                    float armor = scaled.getArmorBonus(stack, mechCoreEff, rStress);
                    float atkSpeed = scaled.getAttackSpeedBonus(stack, mechCoreEff, rStress);
                    if (Float.isFinite(armor)) {
                        totalArmor += armor;
                    }
                    if (Float.isFinite(atkSpeed)) {
                        totalAttackSpeed += atkSpeed;
                    }
                }
            }
        }

        updateAttributeModifier(player, Attributes.ARMOR, CRAFTED_ARMOR_UUID, "lsobodymod.crafted_armor", totalArmor);
        updateAttributeModifier(player, Attributes.ATTACK_SPEED, CRAFTED_ATTACK_SPEED_UUID, "lsobodymod.crafted_attack_speed", totalAttackSpeed);
        return dirty;
    }

    private static void updateAttributeModifier(Player player,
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

    private static boolean isOrganSlotConditionValid(IBodyModificationCapability cap,
                                                     InterfaceSlot iface,
                                                     OrganMountState mount,
                                                     boolean isBioOrgan) {
        if (isBioOrgan && mount.getLocalStability() < 20.0f) {
            return false;
        }
        ProstheticSlot parentArm = iface.parentArmSlot();
        if (parentArm != null) {
            LimbState armState = cap.getLimbState(parentArm);
            if (armState.isAmputated()) {
                return false;
            }
            if (armState.getProstheticStack().is(ModTags.Items.NO_INTERFACE_ARM)) {
                return false;
            }
            if (armState.getTrackType() == LimbTrackType.MECH_PROSTHETIC && armState.getStructuralDurability() <= 0.0f) {
                return false;
            }
            if (isBioOrgan && armState.getTrackType() == LimbTrackType.BIO_PROSTHETIC && armState.getStability() < 20.0f) {
                return false;
            }
        }
        return true;
    }

    /**
     * Called before LSO applies limb damage in {@code BodyDamageUtilInternal.hurtBodyPart}.
     *
     * @return remaining flesh damage to pass to LSO (0 or less cancels LSO limb damage and neighbour overflow)
     */
    public static float onPreHurtBodyPart(Player player, BodyPartEnum part, float damage) {
        if (player == null || part == null || !Float.isFinite(damage) || damage <= 0.0f) {
            return 0.0f;
        }
        if (player.level().isClientSide()) {
            return damage;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return damage;
        }

        ProstheticSlot slot = resolvePrimarySlot(part);
        LimbTrackType track = slot != null ? cap.getLimbState(slot).getTrackType() : LimbTrackType.NATIVE_FLESH;

        // Mechanical limbs never take LSO flesh damage and never overflow to torso/neighbours.
        if (track == LimbTrackType.MECH_PROSTHETIC && slot != null) {
            LimbState limb = cap.getLimbState(slot);
            float absorbedAir = PowerAndCoreLogic.consumeAirShield(cap, damage);
            float mechDamage = Math.max(0.0f, damage - absorbedAir);
            float nextDurability = Math.max(0.0f, limb.getStructuralDurability() - mechDamage);
            limb.setStructuralDurability(nextDurability);
            if (nextDurability <= 0.0f) {
                applyMechanicalShutdownPenalties(player, slot, PERSISTENT_PENALTY_TICKS);
                disableArmOrgans(cap, slot);
            }
            cap.markDirty();
            return 0.0f;
        }

        float remainingDamage = damage;

        // Pneumatic Core gas protection layer also cushions non-mech body parts dynamically.
        if (PowerAndCoreLogic.hasActivePneumaticCore(cap) && cap.getAirBuffer() > 0.0f && remainingDamage > 0.0f) {
            float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
            float shieldRatio = Math.min(0.75f, 0.40f + 0.35f * gMod);
            float absorbedAir = PowerAndCoreLogic.consumeAirShield(cap, remainingDamage * shieldRatio);
            remainingDamage = Math.max(0.0f, remainingDamage - absorbedAir);
            if (remainingDamage <= 0.0f) {
                return 0.0f;
            }
        }

        // ★ Star-mark vanilla Absorption priority (when LSO's absorptionEffectOverride is disabled).
        if (cap.isStarMarked(part) && !Config.Baked.absorptionEffectOverride) {
            float absorption = player.getAbsorptionAmount();
            if (Float.isFinite(absorption) && absorption > 0.0f) {
                float absorbed = Math.min(absorption, remainingDamage);
                player.setAbsorptionAmount(Math.max(0.0f, absorption - absorbed));
                remainingDamage -= absorbed;
                if (remainingDamage <= 0.0f) {
                    return 0.0f;
                }
            } else {
                // Vanilla Player#actuallyHurt consumes Absorption before LivingDamageEvent fires LSO hurtBodyPart.
                // Credit the just-consumed absorption delta on the same tick once so ★ parts still receive protection.
                AbsorptionSnapshot snap = PRE_HURT_ABSORPTION.remove(player.getUUID());
                if (snap != null && snap.gameTime() == player.level().getGameTime() && snap.amount() > 0.0f) {
                    float absorbed = Math.min(snap.amount(), remainingDamage);
                    remainingDamage -= absorbed;
                    if (remainingDamage <= 0.0f) {
                        return 0.0f;
                    }
                }
            }
        }

        // Biological prosthetics lose stability when taking flesh damage, with heavy extra drain at 0 HP.
        if (track == LimbTrackType.BIO_PROSTHETIC && slot != null && remainingDamage > 0.0f) {
            LimbState limb = cap.getLimbState(slot);
            float drain = remainingDamage * 1.5f;
            float healthBefore = getBodyPartHealth(player, part);
            if (healthBefore > 0.0f && healthBefore - remainingDamage <= 0.0f) {
                drain += BIO_ZERO_HP_STABILITY_PENALTY;
            }
            drain *= BioOrganHandler.getStabilityDrainMultiplier(cap, null);
            limb.setStability(limb.getStability() - drain);
            cap.markDirty();
        }

        // Mounted biological organs on head, chest, or arms lose localStability when their body part takes damage.
        if ((part == BodyPartEnum.HEAD || part == BodyPartEnum.CHEST
                || part == BodyPartEnum.LEFT_ARM || part == BodyPartEnum.RIGHT_ARM)
                && remainingDamage > 0.0f) {
            float drain = remainingDamage * 1.5f;
            float healthBefore = getBodyPartHealth(player, part);
            if (healthBefore > 0.0f && healthBefore - remainingDamage <= 0.0f) {
                drain += BIO_ZERO_HP_STABILITY_PENALTY;
            }
            boolean changed = false;
            for (InterfaceSlot iface : InterfaceSlot.values()) {
                if (iface.getBodyPart() == part) {
                    OrganMountState mount = cap.getOrganMount(iface);
                    if (mount.hasOrgan() && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)) {
                        float organDrain = drain * BioOrganHandler.getStabilityDrainMultiplier(cap, mount);
                        mount.setLocalStability(mount.getLocalStability() - organDrain);
                        changed = true;
                    }
                }
            }
            if (changed) {
                cap.markDirty();
            }
        }

        return remainingDamage;
    }

    public static boolean canHealBodyPart(Player player, BodyPartEnum part) {
        if (player == null || part == null) {
            return true;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap != null) {
            ProstheticSlot slot = resolvePrimarySlot(part);
            LimbTrackType track = slot != null ? cap.getLimbState(slot).getTrackType() : LimbTrackType.NATIVE_FLESH;
            if (track == LimbTrackType.MECH_PROSTHETIC) {
                if (!player.level().isClientSide()) {
                    player.displayClientMessage(Component.translatable("message.lsobodymod.mech_limb_no_heal"), true);
                }
                return false;
            }
        }
        return true;
    }

    public static boolean canConsumeWholeBodyHealing(Player player) {
        if (player == null) {
            return true;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return true;
        }
        IBodyDamageCapability bodyDmg = CapabilityUtil.getBodyDamageCapability(player);
        boolean anyNonMechDamaged = false;
        boolean anyMechDamaged = false;

        for (BodyPartEnum part : BodyPartEnum.values()) {
            ProstheticSlot slot = resolvePrimarySlot(part);
            LimbTrackType track = slot != null ? cap.getLimbState(slot).getTrackType() : LimbTrackType.NATIVE_FLESH;
            boolean damaged = bodyDmg == null || bodyDmg.getBodyPartDamage(part) > 0.0f;
            if (track == LimbTrackType.MECH_PROSTHETIC) {
                if (damaged) {
                    anyMechDamaged = true;
                }
            } else if (track != LimbTrackType.AMPUTATED && damaged) {
                anyNonMechDamaged = true;
            }
        }

        if (!anyNonMechDamaged && anyMechDamaged) {
            if (!player.level().isClientSide()) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.mech_limb_no_heal"), true);
            }
            return false;
        }
        return true;
    }

    public static void onPostHealBodyPart(Player player, BodyPartEnum part, float actualHealed) {
        if (player == null || part == null || !Float.isFinite(actualHealed) || actualHealed <= 0.0f || player.level().isClientSide()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        float stabilityDrain = Math.min(2.0f, actualHealed * 0.25f);
        if (stabilityDrain <= 0.0f) {
            return;
        }

        boolean changed = false;
        ProstheticSlot slot = resolvePrimarySlot(part);
        if (slot != null && cap.getLimbState(slot).getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
            LimbState limb = cap.getLimbState(slot);
            limb.setStability(limb.getStability() - stabilityDrain);
            changed = true;
        }

        if (part == BodyPartEnum.HEAD || part == BodyPartEnum.CHEST
                || part == BodyPartEnum.LEFT_ARM || part == BodyPartEnum.RIGHT_ARM) {
            for (InterfaceSlot iface : InterfaceSlot.values()) {
                if (iface.getBodyPart() == part) {
                    OrganMountState mount = cap.getOrganMount(iface);
                    if (mount.hasOrgan() && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)) {
                        mount.setLocalStability(mount.getLocalStability() - stabilityDrain);
                        changed = true;
                    }
                }
            }
        }

        if (changed) {
            cap.markDirty();
        }
    }

    public static float getBodyPartDamage(Player player, BodyPartEnum part) {
        if (player == null || part == null) {
            return -1.0f;
        }
        IBodyDamageCapability bodyDmg = CapabilityUtil.getBodyDamageCapability(player);
        if (bodyDmg == null) {
            return -1.0f;
        }
        return bodyDmg.getBodyPartDamage(part);
    }

    private static float getBodyPartHealth(Player player, BodyPartEnum part) {
        if (player == null || part == null) {
            return -1.0f;
        }
        IBodyDamageCapability bodyDmg = CapabilityUtil.getBodyDamageCapability(player);
        if (bodyDmg == null) {
            return -1.0f;
        }
        return Math.max(0.0f, bodyDmg.getBodyPartMaxHealth(part) - bodyDmg.getBodyPartDamage(part));
    }

    private static void disableArmOrgans(IBodyModificationCapability cap, ProstheticSlot armOrHandSlot) {
        ProstheticSlot armSlot = toArmSlot(armOrHandSlot);
        if (armSlot == null) {
            return;
        }
        for (InterfaceSlot iface : InterfaceSlot.values()) {
            if (iface.parentArmSlot() == armSlot) {
                OrganMountState mount = cap.getOrganMount(iface);
                if (mount.isActive()) {
                    mount.setActive(false);
                }
            }
        }
    }

    private static ProstheticSlot toArmSlot(ProstheticSlot slot) {
        if (slot == null) {
            return null;
        }
        if (slot == ProstheticSlot.LEFT_ARM || slot == ProstheticSlot.LEFT_HAND) {
            return ProstheticSlot.LEFT_ARM;
        }
        if (slot == ProstheticSlot.RIGHT_ARM || slot == ProstheticSlot.RIGHT_HAND) {
            return ProstheticSlot.RIGHT_ARM;
        }
        return null;
    }

    private static void applyMechanicalShutdownPenalties(Player player, ProstheticSlot slot, int durationTicks) {
        if (player.level().isClientSide()) {
            return;
        }
        if (slot.isLeg() || slot.isFoot()) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durationTicks, 1, false, false, true));
        } else if (slot.isArm() || slot.isHand()) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, durationTicks, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, durationTicks, 1, false, false, true));
        }
    }

    private static void applyMechanicalMalfunctionPenalties(Player player, ProstheticSlot slot, int durationTicks) {
        if (player.level().isClientSide()) {
            return;
        }
        if (slot.isLeg() || slot.isFoot()) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durationTicks, 0, false, false, true));
        } else if (slot.isArm() || slot.isHand()) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, durationTicks, 0, false, false, true));
        }
    }

    private static ProstheticSlot resolvePrimarySlot(BodyPartEnum part) {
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
}
