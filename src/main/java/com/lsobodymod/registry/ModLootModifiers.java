package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.loot.BodyModChestLootModifier;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Global Loot Modifier serializers for {@link LSOBodyMod}.
 */
public final class ModLootModifiers {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, LSOBodyMod.MODID);

    public static final RegistryObject<Codec<? extends IGlobalLootModifier>> CHEST_AUGMENTS =
            LOOT_MODIFIERS.register("chest_augments", () -> BodyModChestLootModifier.CODEC);

    private ModLootModifiers() {
    }

    public static void register(IEventBus modEventBus) {
        LOOT_MODIFIERS.register(modEventBus);
    }
}
