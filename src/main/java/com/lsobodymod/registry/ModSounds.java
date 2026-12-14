package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom sound events for surgery, mechanical servo/pneumatic actuation, and biological organs.
 * Backed by {@code assets/lsobodymod/sounds.json} with vanilla-safe sound layering so custom
 * {@code .ogg} overrides can be dropped into resource packs without code changes.
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, LSOBodyMod.MODID);

    public static final RegistryObject<SoundEvent> SURGERY_INSTALL_MECH = register("surgery.install_mech");
    public static final RegistryObject<SoundEvent> SURGERY_INSTALL_BIO = register("surgery.install_bio");
    public static final RegistryObject<SoundEvent> SURGERY_STRIP_FLESH = register("surgery.strip_flesh");
    public static final RegistryObject<SoundEvent> SURGERY_STRIP_MECH = register("surgery.strip_mech");
    public static final RegistryObject<SoundEvent> MECH_SERVO_WHIRR = register("mech.servo_whirr");
    public static final RegistryObject<SoundEvent> MECH_PNEUMATIC_HISS = register("mech.pneumatic_hiss");
    public static final RegistryObject<SoundEvent> MECH_OVERLOAD_SPARK = register("mech.overload_spark");
    public static final RegistryObject<SoundEvent> BIO_ORGAN_PULSE = register("bio.organ_pulse");

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        ResourceLocation id = new ResourceLocation(LSOBodyMod.MODID, name);
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }
}
