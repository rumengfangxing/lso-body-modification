package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Registers sprite-sheet particle providers for the 4 custom {@link ModParticles}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModParticleProviders {
    private ModParticleProviders() {
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.ALIEN_SLASH_ARC.get(), sprites -> new AnimatedBodyParticle.Provider(sprites, 0.85f, 8, 0.0f, true));
        event.registerSpriteSet(ModParticles.ALIEN_NEEDLE_SPLASH.get(), sprites -> new AnimatedBodyParticle.Provider(sprites, 0.25f, 10, 0.15f, false));
        event.registerSpriteSet(ModParticles.ALIEN_SPORE_DRIP.get(), sprites -> new AnimatedBodyParticle.Provider(sprites, 0.22f, 18, 0.25f, false));
        event.registerSpriteSet(ModParticles.MECH_OVERLOAD_SPARK.get(), sprites -> new AnimatedBodyParticle.Provider(sprites, 0.28f, 12, 0.20f, true));
    }

    private static final class AnimatedBodyParticle extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final boolean fullBright;

        private AnimatedBodyParticle(ClientLevel level,
                                     double x, double y, double z,
                                     double vx, double vy, double vz,
                                     SpriteSet sprites,
                                     float quadSize,
                                     int lifetime,
                                     float gravity,
                                     boolean fullBright) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.quadSize = quadSize;
            this.lifetime = Math.max(4, lifetime);
            this.gravity = gravity;
            this.fullBright = fullBright;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.removed) {
                this.setSpriteFromAge(this.sprites);
            }
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        protected int getLightColor(float partialTick) {
            return this.fullBright ? 15728880 : super.getLightColor(partialTick);
        }

        private record Provider(SpriteSet sprites, float quadSize, int lifetime, float gravity, boolean fullBright)
                implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType type,
                                           ClientLevel level,
                                           double x, double y, double z,
                                           double vx, double vy, double vz) {
                return new AnimatedBodyParticle(level, x, y, z, vx, vy, vz, sprites, quadSize, lifetime, gravity, fullBright);
            }
        }
    }
}
