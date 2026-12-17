package com.lsobodymod.logic;

import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.compat.goety.GoetySoulBridge;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.item.ElectricCoreItem;
import com.lsobodymod.item.FurnaceCoreItem;
import com.lsobodymod.item.PneumaticCoreItem;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Evaluates core power bus efficiency (chest primary 1.0f vs abdomen secondary 0.65f vs
 * independent energy 0.0f bus), 3-tier SU/Air/FE bus rules, interface SU ceilings,
 * arm SU conduction multipliers, and bio-core biomass/stability synergy helpers.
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

    /**
     * Returns the arm SU conduction multiplier for an arm/hand slot (or arm-mounted organ).
     * Brass Mechanical Arm (1.30x) &gt; Andesite Mechanical Arm (1.05x) &gt; Drive-Shaft / Crafted (1.00x) &gt; Native/Bio (0.85x).
     */
    public static float getArmConductionMultiplier(IBodyModificationCapability cap, ProstheticSlot slot) {
        if (cap == null || slot == null) {
            return 1.0f;
        }
        ProstheticSlot armSlot;
        if (slot.isArm()) {
            armSlot = slot;
        } else if (slot.isHand()) {
            armSlot = slot.getSide() == LimbSide.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
        } else {
            return 1.0f;
        }

        LimbState armState = cap.getLimbState(armSlot);
        if (armState.isAmputated()) {
            return 0.0f;
        }
        if (armState.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            if (armState.getStructuralDurability() <= 0.0f) {
                return 0.0f;
            }
            ItemStack armStack = armState.getProstheticStack();
            if (armStack.getItem() instanceof IScaledMechProsthetic scaled) {
                return Math.max(0.1f, scaled.getArmConductionEfficiency(armStack));
            }
            if (armStack.getItem() instanceof CraftedProstheticItem || armStack.is(ModItems.MECH_DRIVE_SHAFT_ARM.get())) {
                return 1.0f;
            }
            return 1.0f;
        }
        return 0.85f;
    }

    public static boolean hasActivePneumaticCore(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveCoreMount(slot, mount) && mount.getOrganStack().getItem() instanceof PneumaticCoreItem) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasActiveFurnaceCore(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveCoreMount(slot, mount) && mount.getOrganStack().getItem() instanceof FurnaceCoreItem) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasActiveSideFurnaceCore(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveCoreMount(slot, mount)
                    && mount.getOrganStack().is(ModItems.SIDE_FURNACE_CORE.get())
                    && (mount.getLocalEnergy() > 0.0f || cap.getFuelBurnTicks() > 0)) {
                return true;
            }
        }
        return false;
    }

    public static float getEffectiveAvailablePower(IBodyModificationCapability cap, ProstheticSlot targetLimb) {
        if (cap == null) {
            return 0.0f;
        }
        float total = 0.0f;
        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (isActiveMechCoreMount(cap, slot, mount)) {
                total += mount.getLocalEnergy() * getSlotCoreEfficiency(slot);
            }
        }
        // Endgame downward compatibility: convert FE buffer into universal mechanical power (10 FE = 1 power)
        if (cap.getFeBuffer() >= 10) {
            total += cap.getFeBuffer() / 10.0f;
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
            if (!isActiveMechCoreMount(cap, slot, mount) || mount.getLocalEnergy() <= 0.0f) {
                continue;
            }
            float efficiency = getSlotCoreEfficiency(slot);
            float maxProvided = mount.getLocalEnergy() * efficiency;
            float takeEffective = Math.min(remaining, maxProvided);
            float rawDrain = takeEffective / efficiency;
            mount.setLocalEnergy(mount.getLocalEnergy() - rawDrain);
            remaining -= takeEffective;
        }

        if (remaining > 0.0f && cap.getFeBuffer() >= 10) {
            int maxFePower = cap.getFeBuffer() / 10;
            int needFe = Math.min(cap.getFeBuffer(), (int) Math.ceil(remaining * 10.0f));
            if (maxFePower > 0 && needFe > 0) {
                cap.setFeBuffer(cap.getFeBuffer() - needFe);
                remaining = Math.max(0.0f, remaining - (needFe / 10.0f));
            }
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
            if (isActiveMechCoreMount(cap, slot, mount)) {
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
    public static float getAvailableSU(@Nullable Player player, IBodyModificationCapability cap) {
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
        if (cap.getMaxAirBuffer() > 0.0f && cap.getAirBuffer() > 0.0f) {
            totalSU += 64.0f;
        }
        if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() > 0) {
            totalSU += 128.0f;
        }
        return totalSU;
    }

    private static float getRawCoreOutputSU(@Nullable Player player,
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
        ItemStack organ = mount.getOrganStack();
        if (organ.is(ModTags.Items.MECH_CORES_ENDGAME)) {
            return mount.getLocalEnergy() > 0.0f || (cap != null && cap.getFeBuffer() > 0) ? 1024.0f * eff : 0.0f;
        }
        if (organ.is(ModTags.Items.MECH_CORES_ADVANCED)) {
            if (organ.getItem() instanceof FurnaceCoreItem) {
                return mount.getLocalEnergy() > 0.0f ? 512.0f * eff : 0.0f;
            }
            if (organ.getItem() instanceof PneumaticCoreItem) {
                boolean hasAirOrFood = mount.getLocalEnergy() > 0.0f
                        || (cap != null && cap.getAirBuffer() > 0.0f)
                        || (player != null && (player.getFoodData().getFoodLevel() > 0 || player.getFoodData().getSaturationLevel() > 0.0f));
                return hasAirOrFood ? 512.0f * eff : 0.0f;
            }
            return mount.getLocalEnergy() > 0.0f ? 512.0f * eff : 0.0f;
        }
        if (organ.is(ModTags.Items.MECH_CORES_ENTRY)) {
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

    public static float getSurplusStressFactor(@Nullable Player player, IBodyModificationCapability cap) {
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

    public static void recomputePowerState(IBodyModificationCapability cap) {
        recomputePowerState(null, cap);
    }

    /**
     * Recomputes dynamic Air/FE buffer capacities and core local-energy capacities
     * from installed cores and expansion organs using {@link GrowthFormulaHelper}.
     * Enforces downward-only compatibility: thermal furnace cores do NOT grant Air or FE buffers.
     */
    public static void recomputePowerState(@Nullable Player player, IBodyModificationCapability cap) {
        if (cap == null) {
            return;
        }
        float availSU = getAvailableSU(player, cap);
        float upkeepSU = getUpkeepSU(cap);

        float targetMaxAir = 0.0f;
        int targetMaxFe = 0;
        boolean hasPneumatic = false;
        boolean hasAnyMechCore = false;

        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!isActiveCoreMount(slot, mount) || !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
                continue;
            }
            hasAnyMechCore = true;
            ItemStack organ = mount.getOrganStack();
            float eff = getSlotCoreEfficiency(slot);

            if (organ.getItem() instanceof FurnaceCoreItem furnace) {
                float scaledCap = GrowthFormulaHelper.computeScaledCapacity(
                        furnace.getBaseMaxEnergy(), 0.50f, 0.35f, cap, availSU, upkeepSU
                );
                if (Math.abs(mount.getMaxLocalEnergy() - scaledCap) > 0.5f) {
                    mount.setMaxLocalEnergy(scaledCap);
                }
            } else if (organ.getItem() instanceof PneumaticCoreItem pneumatic) {
                hasPneumatic = true;
                float scaledCap = GrowthFormulaHelper.computeScaledCapacity(
                        pneumatic.getBaseMaxEnergy(), 0.45f, 0.35f, cap, availSU, upkeepSU
                );
                if (Math.abs(mount.getMaxLocalEnergy() - scaledCap) > 0.5f) {
                    mount.setMaxLocalEnergy(scaledCap);
                }
                float coreAir = GrowthFormulaHelper.computeScaledCapacity(
                        120.0f * eff, 0.45f, 0.35f, cap, availSU, upkeepSU
                );
                targetMaxAir = Math.max(targetMaxAir, coreAir);
            } else if (organ.getItem() instanceof ElectricCoreItem electric) {
                float feScaled = GrowthFormulaHelper.computeScaledCapacity(
                        electric.getBaseMaxFe(), 0.60f, 0.50f, cap, availSU, upkeepSU
                );
                targetMaxFe += Math.round(feScaled);
            } else if (organ.is(ModTags.Items.MECH_CORES_ENDGAME)) {
                float feScaled = GrowthFormulaHelper.computeScaledCapacity(
                        10000.0f, 0.50f, 0.50f, cap, availSU, upkeepSU
                );
                targetMaxFe = Math.max(targetMaxFe, Math.round(feScaled));
            }
        }

        // Soul Overload Capacitor in abdomen expands FE capacity when an FE core is active.
        if (targetMaxFe > 0) {
            for (InterfaceSlot abd : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
                OrganMountState abdMount = cap.getOrganMount(abd);
                if (abdMount.isActive() && abdMount.getOrganStack().is(ModItems.SOUL_OVERLOAD_CAPACITOR.get())) {
                    targetMaxFe += Math.round(GrowthFormulaHelper.computeScaledCapacity(
                            12000.0f, 0.50f, 0.50f, cap, availSU, upkeepSU));
                }
            }
        }

        // High-Pressure Air Tank in BACK dynamically expands compressed air & gas shield capacity.
        OrganMountState backMount = cap.getOrganMount(InterfaceSlot.BACK);
        if (backMount.isActive() && backMount.getOrganStack().is(ModItems.HIGH_PRESSURE_AIR_TANK.get()) && hasAnyMechCore) {
            float tankBase = hasPneumatic ? 180.0f : 60.0f;
            targetMaxAir += GrowthFormulaHelper.computeScaledCapacity(tankBase, 0.55f, 0.45f, cap, availSU, upkeepSU);
        }

        if (Math.abs(cap.getMaxAirBuffer() - targetMaxAir) > 0.1f) {
            cap.setMaxAirBuffer(targetMaxAir);
        }
        if (cap.getMaxFeBuffer() != targetMaxFe) {
            cap.setMaxFeBuffer(targetMaxFe);
        }
    }

    /**
     * Server-side 20-tick update for mechanical cores:
     * - Interface SU ceiling overload durability drain &amp; snapping
     * - Entry-tier puppet core hunger sustain (unchanged baseline) + Backtank charging
     * - Advanced furnace / side furnace core fuel burn, LSO heat generation, and fluid-sac auto-fueling
     * - Advanced pneumatic core Backtank / kinetic compression and gas shield regeneration
     * - High-pressure air tank underwater oxygen supply
     */
    public static void tickMechCore(ServerPlayer player, IBodyModificationCapability cap) {
        if (player == null || cap == null) {
            return;
        }
        recomputePowerState(player, cap);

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

        boolean hasEntryCore = false;
        boolean entryNeedsExhaustion = false;
        boolean pneumaticNeedsExhaustion = false;

        for (InterfaceSlot slot : CORE_SLOTS) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!isActiveCoreMount(slot, mount) || !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH)) {
                continue;
            }

            // P0-3: Drain interface durability if upstream core output exceeds interface SU ceiling.
            float rawSU = getRawCoreOutputSU(player, slot, mount, cap);
            float ceiling = getInterfaceSuCeiling(mount);
            if (rawSU > ceiling && Float.isFinite(ceiling)) {
                if (drainOverloadedInterface(player, cap, slot, mount)) {
                    cap.markDirty();
                    continue;
                }
                cap.markDirty();
            }

            ItemStack organ = mount.getOrganStack();
            if (organ.is(ModTags.Items.MECH_CORES_ENTRY)) {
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
            } else if (organ.getItem() instanceof FurnaceCoreItem furnace) {
                // Path C: Auto-draw lava/fuel from implanted Copper Fluid Sac when fuel reserve < 60%.
                if (mount.getMaxLocalEnergy() > 0.0f && mount.getLocalEnergy() < mount.getMaxLocalEnergy() * 0.60f) {
                    FluidSacHandler.tryAutoFeedFurnaceCore(cap, mount);
                }
                if (mount.getLocalEnergy() > 0.0f) {
                    boolean underLoad = upkeepSU > 0.0f || cap.getFuelBurnTicks() < 60;
                    if (underLoad) {
                        float burnDrain = furnace.isSecondary() ? 0.8f : 1.2f;
                        if (upkeepSU > 128.0f) {
                            burnDrain += 0.3f;
                        }
                        mount.setLocalEnergy(mount.getLocalEnergy() - burnDrain);
                        int heatGain = furnace.isSecondary() ? 45 : 65;
                        cap.setFuelBurnTicks(Math.min(600, cap.getFuelBurnTicks() + heatGain));
                        cap.markDirty();
                    }
                }
            } else if (organ.getItem() instanceof PneumaticCoreItem) {
                boolean needsEnergy = mount.getMaxLocalEnergy() > 0.0f
                        && mount.getLocalEnergy() < mount.getMaxLocalEnergy();
                boolean needsAir = cap.getMaxAirBuffer() > 0.0f
                        && cap.getAirBuffer() < cap.getMaxAirBuffer();
                float airGainBase = GrowthFormulaHelper.computeScaledEffect(6.0f, 0.35f, 0.40f, cap, totalSU, upkeepSU);

                // First try drawing compressed air from worn Create Backtank
                float backtankDrained = (needsEnergy || needsAir)
                        ? CreateIntegrationBridge.drainWornBacktank(player, 3.0f)
                        : 0.0f;
                if (backtankDrained > 0.0f) {
                    mount.setLocalEnergy(mount.getLocalEnergy() + backtankDrained * 4.0f);
                    cap.setAirBuffer(cap.getAirBuffer() + backtankDrained * 5.0f);
                    cap.markDirty();
                } else if (hasFoodOrNourished && (needsEnergy || needsAir || upkeepSU > 0.0f)) {
                    pneumaticNeedsExhaustion = true;
                    if (needsEnergy) {
                        mount.setLocalEnergy(mount.getLocalEnergy() + 8.0f);
                    }
                    if (needsAir) {
                        cap.setAirBuffer(cap.getAirBuffer() + airGainBase);
                    }
                    cap.markDirty();
                }

                // Only recharge worn Create Backtank if we did NOT drain a Backtank this tick,
                // and charge a strictly lossy cost (12.0 airBuffer + 8.0 localEnergy -> 2.0 Backtank air)
                // to prevent perpetual-motion energy/air loops.
                if (backtankDrained <= 0.0f
                        && cap.getMaxAirBuffer() > 0.0f
                        && cap.getAirBuffer() >= Math.max(12.0f, cap.getMaxAirBuffer() * 0.85f)
                        && mount.getLocalEnergy() >= 8.0f) {
                    if (CreateIntegrationBridge.chargeWornBacktank(player, 2.0f)) {
                        cap.setAirBuffer(Math.max(0.0f, cap.getAirBuffer() - 12.0f));
                        mount.setLocalEnergy(Math.max(0.0f, mount.getLocalEnergy() - 8.0f));
                        cap.markDirty();
                    }
                }
            } else if (organ.is(ModItems.ELECTRIC_DRIVE_CORE.get())) {
                // Wireless FE charging from nearby base accumulators / Tesla coils within 6 blocks
                if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() < cap.getMaxFeBuffer()) {
                    int gained = tryWirelessChargeFromNearbyBlocks(player, cap.getMaxFeBuffer() - cap.getFeBuffer());
                    if (gained > 0) {
                        cap.setFeBuffer(cap.getFeBuffer() + gained);
                        cap.markDirty();
                    }
                }
            } else if (organ.is(ModItems.SOUL_ELECTRIC_SUB_CORE.get())) {
                // Convert Goety Soul Energy -> FE via SEHelper.decreaseSoulsNoDiscount (anti-exploit)
                if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() < cap.getMaxFeBuffer() && GoetySoulBridge.isGoetyLoaded()) {
                    float fePerSoul = GrowthFormulaHelper.computeScaledEffect(45.0f, 0.40f, 0.35f, cap, totalSU, upkeepSU);
                    int missingFe = cap.getMaxFeBuffer() - cap.getFeBuffer();
                    int wantSouls = Math.min(12, Math.max(1, (int) Math.ceil(missingFe / Math.max(1.0f, fePerSoul))));
                    int spent = GoetySoulBridge.consumeSoulsNoDiscount(player, wantSouls);
                    if (spent > 0) {
                        cap.setFeBuffer(cap.getFeBuffer() + Math.round(spent * fePerSoul));
                        cap.markDirty();
                    }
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

        if (pneumaticNeedsExhaustion && !nourished && (food.getFoodLevel() > 0 || food.getSaturationLevel() > 0.0f)) {
            player.causeFoodExhaustion(0.4f);
        }

        // High-Pressure Air Tank in BACK: underwater oxygen supply
        OrganMountState backMount = cap.getOrganMount(InterfaceSlot.BACK);
        if (backMount.isActive()
                && backMount.getOrganStack().is(ModItems.HIGH_PRESSURE_AIR_TANK.get())
                && player.getAirSupply() < player.getMaxAirSupply() - 30
                && cap.getAirBuffer() >= 2.0f) {
            cap.setAirBuffer(cap.getAirBuffer() - 2.0f);
            int oxygenRestore = Math.round(GrowthFormulaHelper.computeScaledEffect(60.0f, 0.40f, 0.30f, cap, totalSU, upkeepSU));
            player.setAirSupply(Math.min(player.getMaxAirSupply(), player.getAirSupply() + Math.max(20, oxygenRestore)));
            cap.markDirty();
        }

        if (upkeepSU > 0.0f) {
            if (cap.getMaxAirBuffer() > 0.0f && cap.getAirBuffer() > 0.0f) {
                cap.setAirBuffer(Math.max(0.0f, cap.getAirBuffer() - 0.5f));
                cap.markDirty();
            }
            if (cap.getMaxFeBuffer() > 0 && cap.getFeBuffer() > 0) {
                cap.setFeBuffer(Math.max(0, cap.getFeBuffer() - 5));
                cap.markDirty();
            }
        }
        if (cap.isBuffToggleActive() && cap.getAirBuffer() >= 1.0f) {
            cap.setAirBuffer(Math.max(0.0f, cap.getAirBuffer() - 0.5f));
            cap.markDirty();
        }
    }

    private static boolean drainOverloadedInterface(ServerPlayer player,
                                                    IBodyModificationCapability cap,
                                                    InterfaceSlot slot,
                                                    OrganMountState mount) {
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
        // Interface snapped under overload: pop organ to player with full energy/FE/fluid settlement.
        if (mount.hasOrgan()) {
            ItemStack popped = PlayerLimbsMenu.extractMountedOrganForReturn(cap, mount);
            if (!popped.isEmpty()) {
                IBodyPartBehavior behavior = BodyModApi.getPartBehavior(popped);
                if (behavior != null) {
                    behavior.onRemoved(player, cap, null, slot, popped);
                }
                player.getInventory().placeItemBackInInventory(popped);
            }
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

    private static int tryWirelessChargeFromNearbyBlocks(ServerPlayer player, int maxNeeded) {
        if (player == null || maxNeeded <= 0) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        BlockPos playerPos = player.blockPosition();
        ChunkPos centerChunk = new ChunkPos(playerPos);
        int remaining = Math.min(1200, maxNeeded);
        int totalGained = 0;

        for (int cx = centerChunk.x - 1; cx <= centerChunk.x + 1 && remaining > 0; cx++) {
            for (int cz = centerChunk.z - 1; cz <= centerChunk.z + 1 && remaining > 0; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (remaining <= 0) {
                        break;
                    }
                    if (be.getBlockPos().distSqr(playerPos) > 36.0) {
                        continue;
                    }
                    IEnergyStorage storage = be.getCapability(ForgeCapabilities.ENERGY, null).resolve().orElse(null);
                    if (storage == null) {
                        storage = be.getCapability(ForgeCapabilities.ENERGY, Direction.UP).resolve().orElse(null);
                    }
                    if (storage == null) {
                        storage = be.getCapability(ForgeCapabilities.ENERGY, Direction.DOWN).resolve().orElse(null);
                    }
                    if (storage != null && storage.canExtract()) {
                        int extracted = storage.extractEnergy(remaining, false);
                        if (extracted > 0) {
                            totalGained += extracted;
                            remaining -= extracted;
                            be.setChanged();
                            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                    player.getX(), player.getY() + 1.1, player.getZ(),
                                    3, 0.25, 0.25, 0.25, 0.04);
                        }
                    }
                }
            }
        }
        return totalGained;
    }

    private static boolean isActiveMechCoreMount(IBodyModificationCapability cap, InterfaceSlot slot, OrganMountState mount) {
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
            return mount.getLocalEnergy() > 0.0f;
        }
        if (mount.getOrganStack().getItem() instanceof PneumaticCoreItem) {
            return mount.getLocalEnergy() > 0.0f || (cap != null && cap.getAirBuffer() > 0.0f);
        }
        if (mount.getOrganStack().getItem() instanceof ElectricCoreItem) {
            return (cap != null && cap.getFeBuffer() > 0) || mount.getLocalEnergy() > 0.0f;
        }
        return mount.getLocalEnergy() > 0.0f;
    }

    private static boolean isActiveBioCoreMount(InterfaceSlot slot, OrganMountState mount) {
        return isActiveCoreMount(slot, mount)
                && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)
                && !mount.getOrganStack().is(ModTags.Items.ORGANS_MECH);
    }
}
