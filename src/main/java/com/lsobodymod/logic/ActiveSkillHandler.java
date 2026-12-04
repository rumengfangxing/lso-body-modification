package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.network.ActiveSkillPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative handler for body modification keybind actions
 * ({@link ActiveSkillPacket.SkillKey#BUFF_TOGGLE} and {@link ActiveSkillPacket.SkillKey#ACTIVE_TRIGGER}).
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ActiveSkillHandler {
    private static final int ACTIVE_SKILL_COOLDOWN_TICKS = 100;
    private static final long BUFF_TOGGLE_DEBOUNCE_TICKS = 10L;
    private static final float ACTIVE_SKILL_ENERGY_COST = 10.0f;
    private static final int ACTIVE_SKILL_BIOMASS_COST = 10;

    private static final Map<UUID, Long> LAST_BUFF_TOGGLE_TICK = new ConcurrentHashMap<>();

    private ActiveSkillHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            LAST_BUFF_TOGGLE_TICK.remove(event.getEntity().getUUID());
        }
    }

    public static void handle(ServerPlayer player, ActiveSkillPacket.SkillKey key) {
        if (player == null || key == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        long now = player.level().getGameTime();

        if (key == ActiveSkillPacket.SkillKey.BUFF_TOGGLE) {
            Long prev = LAST_BUFF_TOGGLE_TICK.get(player.getUUID());
            if (prev != null && now >= prev && now - prev < BUFF_TOGGLE_DEBOUNCE_TICKS) {
                return;
            }
            LAST_BUFF_TOGGLE_TICK.put(player.getUUID(), now);

            boolean next = !cap.isBuffToggleActive();
            cap.setBuffToggleActive(next);
            cap.markDirty();
            player.displayClientMessage(
                    Component.translatableWithFallback(
                            next ? "message.lsobodymod.buff_toggle.on" : "message.lsobodymod.buff_toggle.off",
                            next ? "Augment Buffs: ON" : "Augment Buffs: OFF"
                    ),
                    true
            );
            return;
        }

        if (key == ActiveSkillPacket.SkillKey.ACTIVE_TRIGGER) {
            int cooldown = cap.getActiveSkillCooldownTicks();
            if (cooldown > 0) {
                player.displayClientMessage(
                        Component.translatableWithFallback(
                                "message.lsobodymod.skill_cooldown",
                                "Skill on cooldown (%ds)",
                                Math.max(1, (cooldown + 19) / 20)
                        ),
                        true
                );
                return;
            }

            boolean paid = false;
            if (PowerAndCoreLogic.hasActiveMechCore(cap)) {
                if (PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f
                        && PowerAndCoreLogic.consumePower(cap, null, ACTIVE_SKILL_ENERGY_COST)) {
                    paid = true;
                }
            } else if (PowerAndCoreLogic.hasActiveBioCore(cap)) {
                var bridge = BiomassBridgeRegistry.get();
                if (bridge.isFungified(player) && bridge.consumeBiomass(player, ACTIVE_SKILL_BIOMASS_COST)) {
                    paid = true;
                }
            }

            if (!paid) {
                player.displayClientMessage(
                        Component.translatableWithFallback(
                                "message.lsobodymod.no_power_source",
                                "No active core power source"
                        ),
                        true
                );
                return;
            }

            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, false, false, true));
            cap.setActiveSkillCooldownTicks(ACTIVE_SKILL_COOLDOWN_TICKS);
            cap.markDirty();
        }
    }
}
