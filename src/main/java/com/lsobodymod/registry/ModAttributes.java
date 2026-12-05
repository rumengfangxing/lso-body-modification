package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom Forge entity attributes for the Biological Modification line:
 * Laceration (撕裂), Projection (投射), and Toxicity (毒素).
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModAttributes {
    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.ATTRIBUTES, LSOBodyMod.MODID);

    public static final RegistryObject<Attribute> LACERATION = ATTRIBUTES.register(
            "laceration",
            () -> new RangedAttribute("attribute.name.lsobodymod.laceration", 0.0D, 0.0D, 1024.0D).setSyncable(true)
    );

    public static final RegistryObject<Attribute> PROJECTION = ATTRIBUTES.register(
            "projection",
            () -> new RangedAttribute("attribute.name.lsobodymod.projection", 0.0D, 0.0D, 1024.0D).setSyncable(true)
    );

    public static final RegistryObject<Attribute> TOXICITY = ATTRIBUTES.register(
            "toxicity",
            () -> new RangedAttribute("attribute.name.lsobodymod.toxicity", 0.0D, 0.0D, 1024.0D).setSyncable(true)
    );

    private ModAttributes() {
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }

    @SubscribeEvent
    public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, LACERATION.get());
        event.add(EntityType.PLAYER, PROJECTION.get());
        event.add(EntityType.PLAYER, TOXICITY.get());
    }
}
