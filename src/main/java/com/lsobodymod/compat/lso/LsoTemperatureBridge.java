package com.lsobodymod.compat.lso;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.PowerAndCoreLogic;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import sfiomn.legendarysurvivaloverhaul.api.temperature.DynamicModifierBase;
import sfiomn.legendarysurvivaloverhaul.api.temperature.ModifierBase;
import sfiomn.legendarysurvivaloverhaul.registry.TemperatureModifierRegistry;

/**
 * Registers LSO temperature modifiers for body modification heat generation
 * and dynamic water-cooling / thermal regulation.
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
                return Math.min(6.0f, 1.5f + (burnTicks / 200.0f));
            }
            return 0.0f;
        }
    }

    private static final class BodyModCoolingModifier extends DynamicModifierBase {
        @Override
        public float applyDynamicPlayerInfluence(Player player, float currentTemperature, float currentResistance) {
            if (player == null || currentTemperature <= 25.0f) {
                return 0.0f;
            }
            IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
            if (cap == null || !cap.isBuffToggleActive()) {
                return 0.0f;
            }
            if (cap.getAirBuffer() < 1.0f) {
                return 0.0f;
            }
            return -Math.min(5.0f, (currentTemperature - 25.0f) * 0.35f);
        }
    }
}
