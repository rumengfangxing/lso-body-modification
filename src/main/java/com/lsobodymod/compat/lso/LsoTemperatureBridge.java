package com.lsobodymod.compat.lso;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.BioOrganHandler;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.SprintBLimbOrganHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import sfiomn.legendarysurvivaloverhaul.api.temperature.DynamicModifierBase;
import sfiomn.legendarysurvivaloverhaul.api.temperature.ModifierBase;
import sfiomn.legendarysurvivaloverhaul.registry.TemperatureModifierRegistry;

/**
 * Registers LSO temperature modifiers for body modification heat generation,
 * cold-biome side-furnace insulation, and dynamic water/air cooling.
 * Note: LSO thirst is disabled in this modpack; water only regulates temperature and extinguishes fire.
 */
public final class LsoTemperatureBridge {
    public static final DeferredRegister<ModifierBase> MODIFIERS =
            DeferredRegister.create(TemperatureModifierRegistry.MODIFIERS_RESOURCE, LSOBodyMod.MODID);
    public static final DeferredRegister<DynamicModifierBase> DYNAMIC_MODIFIERS =
            DeferredRegister.create(TemperatureModifierRegistry.DYNAMIC_MODIFIERS_RESOURCE, LSOBodyMod.MODID);

    public static final RegistryObject<ModifierBase> BODY_MOD_HEAT =
            MODIFIERS.register("body_mod_heat", BodyModHeatModifier::new);
    public static final RegistryObject<DynamicModifierBase> BODY_MOD_COOLING =
            DYNAMIC_MODIFIERS.register("body_mod_cooling", BodyModCoolingModifier::new);

    private LsoTemperatureBridge() {
    }

    public static void register(IEventBus modEventBus) {
        MODIFIERS.register(modEventBus);
        DYNAMIC_MODIFIERS.register(modEventBus);
    }

    private static final class BodyModHeatModifier extends ModifierBase {
        @Override
        public float getPlayerInfluence(Player player) {
            if (player == null) {
                return 0.0f;
            }
            IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
            if (cap == null) {
                return 0.0f;
            }
            int burnTicks = cap.getFuelBurnTicks();
            if (burnTicks > 0) {
                float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
                float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
                float baseHeat = 1.8f + (burnTicks / 160.0f);
                float scaled = GrowthFormulaHelper.computeScaledEffect(baseHeat, 0.35f, 0.35f, cap, availSU, upkeepSU);
                return Math.min(8.0f, scaled);
            }
            return 0.0f;
        }
    }

    private static final class BodyModCoolingModifier extends DynamicModifierBase {
        @Override
        public float applyDynamicPlayerInfluence(Player player, float currentTemperature, float currentResistance) {
            if (player == null) {
                return 0.0f;
            }
            IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
            if (cap == null) {
                return 0.0f;
            }

            // Cold snow-mountain insulation from active (Secondary) Side Furnace Core or Flesh Core homeostasis
            if (currentTemperature < 16.0f) {
                float warmth = 0.0f;
                if (PowerAndCoreLogic.hasActiveSideFurnaceCore(cap)) {
                    float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
                    boolean hasPrimaryCore = cap.getOrganMount(InterfaceSlot.CHEST).isActive();
                    float synergy = hasPrimaryCore ? 1.25f : 1.0f;
                    float warmFactor = (0.45f + 0.30f * gMod) * synergy;
                    warmth += Math.min(8.0f, (16.0f - currentTemperature) * warmFactor);
                }
                if (BioOrganHandler.hasActiveFleshCore(cap)) {
                    float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
                    float bioWarm = GrowthFormulaHelper.computeScaledEffect(
                            (16.0f - currentTemperature) * 0.30f, 0.30f, 0.25f, cap, bioSU, 0.0f
                    );
                    warmth += Math.min(5.5f, bioWarm);
                }
                if (warmth > 0.0f) {
                    return Math.min(9.5f, warmth);
                }
            }

            // Hot-environment cooling from compressed-air buff toggle, Copper Fluid Sac water, Shoulder Exhaust Vents, and Fungal Sac
            if (currentTemperature > 24.0f) {
                float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
                float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
                float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
                float cooling = 0.0f;
                int vents = SprintBLimbOrganHandler.countActiveShoulderExhaustVents(cap);
                if (vents > 0) {
                    float ventCool = Math.min(4.0f * vents, (currentTemperature - 24.0f) * (0.30f + 0.25f * gMod) * vents);
                    cooling += ventCool;
                }
                if (BioOrganHandler.hasActiveAbdomenFungalSac(cap)) {
                    float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
                    float sporeCool = GrowthFormulaHelper.computeScaledEffect(
                            (currentTemperature - 24.0f) * 0.28f, 0.30f, 0.25f, cap, bioSU, 0.0f
                    );
                    cooling += Math.min(4.5f, sporeCool);
                }
                if (currentTemperature > 25.0f) {
                    if (cap.isBuffToggleActive() && cap.getAirBuffer() >= 1.0f) {
                        float airCool = GrowthFormulaHelper.computeScaledEffect(
                                (currentTemperature - 25.0f) * 0.35f, 0.25f, 0.25f, cap, availSU, upkeepSU
                        );
                        cooling += Math.min(5.0f, airCool);
                    }
                    if (FluidSacHandler.hasActiveCoolingWater(cap)) {
                        float waterCool = GrowthFormulaHelper.computeScaledEffect(
                                (currentTemperature - 25.0f) * 0.40f, 0.30f, 0.20f, cap, availSU, upkeepSU
                        );
                        cooling += Math.min(6.5f, waterCool);
                    }
                }
                return -Math.min(11.0f, cooling);
            }

            return 0.0f;
        }
    }
}
