package com.lsobodymod.logic;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Evaluates core power bus efficiency (chest primary 1.0f vs abdomen secondary 0.65f vs
 * independent energy 0.0f bus), 3-tier SU/Air/FE bus rules, interface SU ceilings,
 * and bio-core biomass/stability synergy helpers.
 */
public final class PowerAndCoreLogic {
    public static final float PRIMARY_CORE_EFFICIENCY = 1.0f;
    public static final float SECONDARY_CORE_EFFICIENCY = 0.65f;
    public static final float INDEPENDENT_MECH_TIER = 0.5f;
    public static final float INDEPENDENT_BUS_EFFICIENCY = 0.0f;
    public static final float SILK_INTERFACE_MAX_SU = 256.0f;

    private static final String TAG_INTERFACE_DURABILITY = "lsobodymod_interface_durability";
    private static final float DEFAULT_SILK_INTERFACE_DURABILITY = 100.0f;
    private static final float OVERLOAD_DURABILITY_DRAIN = 5.0f;

    private static final ResourceLocation NOURISHMENT_EFFECT_ID =
            new ResourceLocation("farmersdelight", "nourishment");

    private static final InterfaceSlot[] CORE_SLOTS = {
            InterfaceSlot.CHEST,
            InterfaceSlot.LEFT_ABDOMEN,
            InterfaceSlot.RIGHT_ABDOMEN
    };

    private PowerAndCoreLogic() {
    }

    public static float getSlotCoreEfficiency(InterfaceSlot slot) {
        if (slot == null) {
            return INDEPENDENT_BUS_EFFICIENCY;
        }
        if (slot.isPrimaryCoreSlot()) {
            return PRIMARY_CORE_EFFICIENCY;
        }
        if (slot.isSecondaryCoreSlot()) {
            return SECONDARY_CORE_EFFICIENCY;
        }
        return INDEPENDENT_BUS_EFFICIENCY;
    }

    public static float getActiveCoreEfficiency(IBodyModificationCapability cap) {
        if (cap == null) {
            return INDEPENDENT_BUS_EFFICIENCY;
        }
        float best = INDEPENDENT_BUS_EFFICIENCY;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveCoreMount(slot, mount)) {
                best = Math.max(best, getSlotCoreEfficiency(slot));
            }
        }
        return best;
    }

    public static float getEffectiveAvailablePower(IBodyModificationCapability cap, ProstheticSlot targetLimb) {
        if (cap == null) {
            return 0.0f;
        }
        float total = 0.0f;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveMechCoreMount(slot, mount)) {
                total += mount.getLocalEnergy() * getSlotCoreEfficiency(slot);
            }
        }
        if (targetLimb != null) {
            LimbState limb = cap.getLimbState(targetLimb);
            total += limb.getEnergy();
        }
        return total;
    }

    public static boolean consumePower(IBodyModificationCapability cap, ProstheticSlot targetLimb, float requiredPower) {
        if (cap == null || !Float.isFinite(requiredPower) || requiredPower < 0.0f) {
            return false;
        }
        if (requiredPower == 0.0f) {
            return true;
        }
        if (getEffectiveAvailablePower(cap, targetLimb) + 1e-4f < requiredPower) {
            return false;
        }

        float remaining = requiredPower;
        for (InterfaceSlot slot : CORE_SLOTS) {
            if (remaining <= 0.0f) {
                break;
            }
            OrganMountState mount = cap.getOrganMount(slot);
            if (!isActiveMechCoreMount(slot, mount) || mount.getLocalEnergy() <= 0.0f) {
                continue;
            }
            float efficiency = getSlotCoreEfficiency(slot);
            float maxProvided = mount.getLocalEnergy() * efficiency;
            float takeEffective = Math.min(remaining, maxProvided);
            float rawDrain = takeEffective / efficiency;
            mount.setLocalEnergy(mount.getLocalEnergy() - rawDrain);
            remaining -= takeEffective;
        }

        if (remaining > 0.0f && targetLimb != null) {
            LimbState limb = cap.getLimbState(targetLimb);
            float takeLocal = Math.min(remaining, limb.getEnergy());
            limb.setEnergy(limb.getEnergy() - takeLocal);
            remaining -= takeLocal;
        }

        cap.markDirty();
        return remaining <= 1e-4f;
    }

    public static float getMechCoreEfficiency(IBodyModificationCapability cap) {
        if (cap == null) {
            return INDEPENDENT_BUS_EFFICIENCY;
        }
        float best = INDEPENDENT_BUS_EFFICIENCY;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveMechCoreMount(slot, mount)) {
                best = Math.max(best, getSlotCoreEfficiency(slot));
            }
        }
        return best;
    }

    public static boolean hasActiveMechCore(IBodyModificationCapability cap) {
        return getMechCoreEfficiency(cap) > INDEPENDENT_BUS_EFFICIENCY;
    }

    public static float getMechanicalPowerTier(IBodyModificationCapability cap, ProstheticSlot targetLimb) {
        if (cap == null) {
            return 0.0f;
        }
        float coreEff = getMechCoreEfficiency(cap);
        if (coreEff > INDEPENDENT_BUS_EFFICIENCY) {
            return coreEff;
        }
        if (targetLimb != null && cap.getLimbState(targetLimb).getEnergy() > 0.0f) {
            return INDEPENDENT_MECH_TIER;
        }
        return 0.0f;
    }

    public static boolean isLimbPowered(IBodyModificationCapability cap, ProstheticSlot targetLimb) {
        return getMechanicalPowerTier(cap, targetLimb) > 0.0f;
    }

    public static boolean isOrganPowered(IBodyModificationCapability cap, InterfaceSlot slot) {
        if (cap == null || slot == null) {
            return false;
        }
        OrganMountState mount = cap.getOrganMount(slot);
        if (!mount.isActive()) {
            return false;
        }
        if (mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
            return mount.getLocalEnergy() > 0.0f || hasActiveMechCore(cap);
        }
        return true;
    }

    /**
     * Returns the SU ceiling imposed by the interface in {@code mount}
     * ({@value #SILK_INTERFACE_MAX_SU} SU for {@code silk_tendon_interface}, unlimited otherwise).
     */
    public static float getInterfaceSuCeiling(OrganMountState mount) {
        if (mount == null || !mount.hasInterface()) {
            return 0.0f;
        }
        if (mount.getInterfaceStack().is(ModItems.SILK_TENDON_INTERFACE.get())) {
            return SILK_INTERFACE_MAX_SU;
        }
        return Float.POSITIVE_INFINITY;
    }

    /**
     * Computes total available Stress Units (SU) from valid mechanical cores (clamped by
     * interface SU ceilings) and active Air/FE buffers.
     */
    public static float getAvailableSU(Player player, IBodyModificationCapability cap) {
        if (cap == null) {
            return 0.0f;
        }
        float totalSU = 0.0f;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            float rawSU = getRawCoreOutputSU(player, slot, mount, cap);
            if (rawSU > 0.0f) {
                float ceiling = getInterfaceSuCeiling(mount);
                totalSU += Math.min(rawSU, ceiling);
            }
        }
        float upkeepSU = getUpkeepSU(cap);
        if (upkeepSU > 0.0f) {
            if (cap.getMaxAirBuffer() > 0.0f && cap.getAirBuffer() > 0.0f) {
                totalSU += 64.0f;
            }
            if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() > 0) {
                totalSU += 128.0f;
            }
        }
        return totalSU;
    }

    private static float getRawCoreOutputSU(Player player,
                                            InterfaceSlot slot,
                                            OrganMountState mount,
                                            IBodyModificationCapability cap) {
        if (!isActiveCoreMount(slot, mount) || !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
            return 0.0f;
        }
        if (slot.isPrimaryCoreSlot() && !mount.getInterfaceStack().is(ModTags.Items.INTERFACES_MECHANICAL)) {
            return 0.0f;
        }
        float eff = getSlotCoreEfficiency(slot);
        if (eff <= 0.0f) {
            return 0.0f;
        }
        if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ENDGAME)) {
            return mount.getLocalEnergy() > 0.0f ? 1024.0f * eff : 0.0f;
        }
        if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ADVANCED)) {
            boolean hasEnergyOrFuel = mount.getLocalEnergy() > 0.0f || (cap != null && cap.getFuelBurnTicks() > 0);
            return hasEnergyOrFuel ? 512.0f * eff : 0.0f;
        }
        if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ENTRY)) {
            boolean hasHungerOrEnergy = (player != null
                    && (player.getFoodData().getFoodLevel() > 0 || player.getFoodData().getSaturationLevel() > 0.0f))
                    || mount.getLocalEnergy() > 0.0f;
            return hasHungerOrEnergy ? 256.0f * eff : 0.0f;
        }
        return 0.0f;
    }

    public static float getUpkeepSU(IBodyModificationCapability cap) {
        if (cap == null) {
            return 0.0f;
        }
        float upkeep = 0.0f;
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC && limb.getStructuralDurability() > 0.0f) {
                upkeep += 32.0f;
            }
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            if (slot.isPrimaryCoreSlot() || slot.isSecondaryCoreSlot()) {
                continue;
            }
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.isActive() && mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
                upkeep += 16.0f;
            }
        }
        return upkeep;
    }

    public static float getSurplusStressFactor(Player player, IBodyModificationCapability cap) {
        return GrowthFormulaHelper.getSurplusStressFactor(
                getAvailableSU(player, cap),
                getUpkeepSU(cap)
        );
    }

    public static float consumeAirShield(IBodyModificationCapability cap, float amount) {
        if (cap == null || !Float.isFinite(amount) || amount <= 0.0f) {
            return 0.0f;
        }
        float current = cap.getAirBuffer();
        if (current <= 0.0f) {
            return 0.0f;
        }
        float absorbed = Math.min(current, amount);
        cap.setAirBuffer(current - absorbed);
        cap.markDirty();
        return absorbed;
    }

    /**
     * Recomputes dynamic Air/FE buffer capacities from installed cores.
     */
    public static void recomputePowerState(IBodyModificationCapability cap) {
        if (cap == null) {
            return;
        }
        float targetMaxAir = 0.0f;
        int targetMaxFe = 0;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!isActiveCoreMount(slot, mount) || !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
                continue;
            }
            if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ADVANCED)) {
                targetMaxAir = Math.max(targetMaxAir, 100.0f);
            } else if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ENDGAME)) {
                targetMaxAir = Math.max(targetMaxAir, 100.0f);
                targetMaxFe = Math.max(targetMaxFe, 1000);
            }
        }
        if (Float.compare(cap.getMaxAirBuffer(), targetMaxAir) != 0) {
            cap.setMaxAirBuffer(targetMaxAir);
        }
        if (cap.getMaxFeBuffer() != targetMaxFe) {
            cap.setMaxFeBuffer(targetMaxFe);
        }
    }

    /**
     * Server-side 20-tick update for mechanical cores:
     * - Interface SU ceiling overload durability drain &amp; snapping
     * - Entry-tier puppet core hunger sustain (only when charging or under load) + Backtank charging
     * - Active skill cooldown &amp; fuel burn decay
     */
    public static void tickMechCore(ServerPlayer player, IBodyModificationCapability cap) {
        if (player == null || cap == null) {
            return;
        }
        recomputePowerState(cap);

        if (cap.getActiveSkillCooldownTicks() > 0) {
            cap.setActiveSkillCooldownTicks(Math.max(0, cap.getActiveSkillCooldownTicks() - 20));
        }
        if (cap.getFuelBurnTicks() > 0) {
            cap.setFuelBurnTicks(Math.max(0, cap.getFuelBurnTicks() - 20));
        }

        MobEffect nourishment = ForgeRegistries.MOB_EFFECTS.getValue(NOURISHMENT_EFFECT_ID);
        boolean nourished = nourishment != null && player.hasEffect(nourishment);
        FoodData food = player.getFoodData();
        boolean hasFoodOrNourished = food.getFoodLevel() > 0 || food.getSaturationLevel() > 0.0f || nourished;

        float upkeepSU = getUpkeepSU(cap);
        float totalSU = getAvailableSU(player, cap);
        if (totalSU <= 0.0f) {
            upkeepSU = getUpkeepSU(cap);
        }
        boolean hasEntryCore = false;
        boolean entryNeedsExhaustion = false;

        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!isActiveCoreMount(slot, mount) || !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
                continue;
            }

            // P0-3: Drain interface durability if upstream core output exceeds interface SU ceiling.
            float rawSU = getRawCoreOutputSU(player, slot, mount, cap);
            float ceiling = getInterfaceSuCeiling(mount);
            if (rawSU > ceiling && Float.isFinite(ceiling)) {
                if (drainOverloadedInterface(player, mount)) {
                    cap.markDirty();
                    continue;
                }
                cap.markDirty();
            }

            if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ENTRY)) {
                hasEntryCore = true;
                boolean needsEnergy = mount.getMaxLocalEnergy() > 0.0f
                        && mount.getLocalEnergy() < mount.getMaxLocalEnergy();
                if (needsEnergy || upkeepSU > 0.0f) {
                    entryNeedsExhaustion = true;
                }
                if (hasFoodOrNourished && needsEnergy) {
                    mount.setLocalEnergy(Math.min(mount.getMaxLocalEnergy(), mount.getLocalEnergy() + 5.0f));
                    cap.markDirty();
                }
            }
        }

        if (hasEntryCore && entryNeedsExhaustion) {
            if (!nourished && (food.getFoodLevel() > 0 || food.getSaturationLevel() > 0.0f)) {
                player.causeFoodExhaustion(0.8f);
            }
            if (hasFoodOrNourished) {
                CreateIntegrationBridge.chargeWornBacktank(player, 2.0f);
            }
        }

        // P1-7: Write positive fuelBurnTicks when mechanical cores are actively running under load.
        if (hasActiveMechCore(cap) && (upkeepSU > 0.0f || entryNeedsExhaustion)) {
            cap.setFuelBurnTicks(Math.min(400, cap.getFuelBurnTicks() + 40));
        }

        if (upkeepSU > 0.0f) {
            if (cap.getMaxAirBuffer() > 0.0f && cap.getAirBuffer() > 0.0f) {
                cap.setAirBuffer(Math.max(0.0f, cap.getAirBuffer() - 0.5f));
            }
            if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() > 0) {
                cap.setFeBuffer(Math.max(0, cap.getFeBuffer() - 5));
            }
        }
        if (cap.isBuffToggleActive() && cap.getAirBuffer() >= 1.0f) {
            cap.setAirBuffer(Math.max(0.0f, cap.getAirBuffer() - 0.5f));
        }
    }

    private static boolean drainOverloadedInterface(ServerPlayer player, OrganMountState mount) {
        ItemStack ifaceStack = mount.getInterfaceStack();
        if (ifaceStack.isEmpty()) {
            return false;
        }
        CompoundTag tag = ifaceStack.getOrCreateTag();
        float cur = tag.contains(TAG_INTERFACE_DURABILITY)
                ? tag.getFloat(TAG_INTERFACE_DURABILITY)
                : DEFAULT_SILK_INTERFACE_DURABILITY;
        float next = cur - OVERLOAD_DURABILITY_DRAIN;
        if (next > 0.0f) {
            tag.putFloat(TAG_INTERFACE_DURABILITY, next);
            return false;
        }
        // Interface snapped under overload: pop organ to player and destroy interface.
        if (mount.hasOrgan()) {
            player.getInventory().placeItemBackInInventory(mount.getOrganStack().copy());
        }
        mount.clear();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 1.0f);
        return true;
    }

    public static float getBioCoreEfficiency(IBodyModificationCapability cap) {
        if (cap == null) {
            return INDEPENDENT_BUS_EFFICIENCY;
        }
        float best = INDEPENDENT_BUS_EFFICIENCY;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveBioCoreMount(slot, mount)) {
                best = Math.max(best, getSlotCoreEfficiency(slot));
            }
        }
        return best;
    }

    public static boolean hasActiveBioCore(IBodyModificationCapability cap) {
        return getBioCoreEfficiency(cap) > INDEPENDENT_BUS_EFFICIENCY;
    }

    public static boolean trySynergizeBioStability(Player player,
                                                  IBodyModificationCapability cap,
                                                  ProstheticSlot slot,
                                                  float baseStabilityGain,
                                                  int biomassCost) {
        if (player == null || cap == null || slot == null || baseStabilityGain <= 0.0f || biomassCost <= 0) {
            return false;
        }
        LimbState limb = cap.getLimbState(slot);
        if (limb.getTrackType() != LimbTrackType.BIO_PROSTHETIC || limb.getStability() >= 100.0f) {
            return false;
        }
        float bioEfficiency = getBioCoreEfficiency(cap);
        if (bioEfficiency <= 0.0f) {
            return false;
        }
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        if (!bridge.isFungified(player) || !bridge.consumeBiomass(player, biomassCost)) {
            return false;
        }
        float gain = baseStabilityGain * bioEfficiency;
        limb.setStability(limb.getStability() + gain);
        cap.markDirty();
        return true;
    }

    private static boolean isActiveCoreMount(InterfaceSlot slot, OrganMountState mount) {
        if (mount == null || !mount.isActive()) {
            return false;
        }
        if (slot.isPrimaryCoreSlot()) {
            return mount.getOrganStack().is(ModTags.Items.ORGAN_CORE_PRIMARY);
        }
        if (slot.isSecondaryCoreSlot()) {
            return mount.getOrganStack().is(ModTags.Items.ORGAN_CORE_SECONDARY);
        }
        return false;
    }

    private static boolean isActiveMechCoreMount(InterfaceSlot slot, OrganMountState mount) {
        if (!isActiveCoreMount(slot, mount)) {
            return false;
        }
        if (!mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)
                || mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)) {
            return false;
        }
        if (slot.isPrimaryCoreSlot() && !mount.getInterfaceStack().is(ModTags.Items.INTERFACES_MECHANICAL)) {
            return false;
        }
        if (mount.getOrganStack().is(ModTags.Items.MECH_CORES_ENTRY)) {
            return mount.getLocalEnergy() > 0.0f || mount.isActive();
        }
        return mount.getLocalEnergy() > 0.0f;
    }

    private static boolean isActiveBioCoreMount(InterfaceSlot slot, OrganMountState mount) {
        return isActiveCoreMount(slot, mount)
                && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)
                && !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH);
    }
}
