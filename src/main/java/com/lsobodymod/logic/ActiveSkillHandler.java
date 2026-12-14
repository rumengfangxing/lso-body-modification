package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModSkillProvider;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.network.ActiveSkillPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative handler for body modification keybind actions
 * ({@link ActiveSkillPacket.SkillKey#BUFF_TOGGLE} and {@link ActiveSkillPacket.SkillKey#ACTIVE_TRIGGER}).
 * Routes active skills and buff toggle notifications to mounted {@link IBodyModSkillProvider}
 * organs and prosthetics while preserving Sprint A core-surge fallback.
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
            notifyBuffToggleProviders(player, cap, next);
            PlayerLimbsMenu.syncCapability(player, cap);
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

            int providerCooldown = dispatchActiveSkillProviders(player, cap);
            if (providerCooldown > 0) {
                cap.setActiveSkillCooldownTicks(providerCooldown);
                PlayerLimbsMenu.syncCapability(player, cap);
                return;
            }

            // Fallback Sprint A core surge when no custom IBodyModSkillProvider fired.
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
            PlayerLimbsMenu.syncCapability(player, cap);
        }
    }

    private static void notifyBuffToggleProviders(ServerPlayer player, IBodyModificationCapability cap, boolean active) {
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive()) {
                continue;
            }
            ItemStack organStack = mount.getOrganStack();
            if (organStack.getItem() instanceof IBodyModSkillProvider provider) {
                provider.onBuffToggleChanged(player, cap, organStack, active, null, slot);
            }
        }
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated()) {
                continue;
            }
            if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC && limb.getStructuralDurability() <= 0.0f) {
                continue;
            }
            ItemStack stack = limb.getProstheticStack();
            if (stack.getItem() instanceof IBodyModSkillProvider provider) {
                provider.onBuffToggleChanged(player, cap, stack, active, slot, null);
            }
        }
    }

    private static int dispatchActiveSkillProviders(ServerPlayer player, IBodyModificationCapability cap) {
        int maxCooldown = 0;

        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.isActive() || !PowerAndCoreLogic.isOrganPowered(cap, slot)) {
                continue;
            }
            ItemStack organStack = mount.getOrganStack();
            if (organStack.getItem() instanceof IBodyModSkillProvider provider) {
                int cd = provider.triggerActiveSkill(player, cap, organStack, null, slot);
                if (cd > 0) {
                    maxCooldown = Math.max(maxCooldown, cd);
                }
            } else {
                IBodyPartBehavior behavior = BodyModApi.getPartBehavior(organStack);
                if (behavior != null && behavior.onActiveSkill(player, cap, null, slot, organStack)) {
                    maxCooldown = Math.max(maxCooldown, ACTIVE_SKILL_COOLDOWN_TICKS);
                }
            }
        }

        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated()) {
                continue;
            }
            if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
                if (limb.getStructuralDurability() <= 0.0f || !PowerAndCoreLogic.isLimbPowered(cap, slot)) {
                    continue;
                }
            }
            ItemStack stack = limb.getProstheticStack();
            if (stack.getItem() instanceof IBodyModSkillProvider provider) {
                int cd = provider.triggerActiveSkill(player, cap, stack, slot, null);
                if (cd > 0) {
                    maxCooldown = Math.max(maxCooldown, cd);
                }
            } else {
                IBodyPartBehavior behavior = BodyModApi.getPartBehavior(stack);
                if (behavior != null && behavior.onActiveSkill(player, cap, slot, null, stack)) {
                    maxCooldown = Math.max(maxCooldown, ACTIVE_SKILL_COOLDOWN_TICKS);
                }
            }
        }

        return maxCooldown;
    }
}
