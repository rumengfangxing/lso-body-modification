package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registers the 4 custom particle types backed by {@code assets/lsobodymod/particles/*.json}.
 */
public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, LSOBodyMod.MODID);

    public static final RegistryObject<SimpleParticleType> ALIEN_SLASH_ARC =
            PARTICLES.register("alien_slash_arc", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> ALIEN_NEEDLE_SPLASH =
            PARTICLES.register("alien_needle_splash", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> ALIEN_SPORE_DRIP =
            PARTICLES.register("alien_spore_drip", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> MECH_OVERLOAD_SPARK =
            PARTICLES.register("mech_overload_spark", () -> new SimpleParticleType(true));

    private ModParticles() {
    }

    public static void register(IEventBus modEventBus) {
        PARTICLES.register(modEventBus);
    }
}
