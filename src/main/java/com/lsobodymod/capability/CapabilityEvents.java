package com.lsobodymod.capability;

import com.lsobodymod.api.IBodyModificationCapability;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Registers, attaches, and clones {@link IBodyModificationCapability} on players.
 */
public final class CapabilityEvents {
    private CapabilityEvents() {
    }

    public static void register(IEventBus modEventBus, IEventBus forgeEventBus) {
        modEventBus.addListener(CapabilityEvents::onRegisterCapabilities);
        forgeEventBus.addGenericListener(Entity.class, CapabilityEvents::onAttachCapabilities);
        forgeEventBus.addListener(CapabilityEvents::onPlayerClone);
    }

    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(IBodyModificationCapability.class);
    }

    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            BodyModificationProvider provider = new BodyModificationProvider();
            event.addCapability(BodyModificationProvider.CAPABILITY_ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player clone = event.getEntity();

        original.reviveCaps();
        try {
            original.getCapability(BodyModificationProvider.BODY_MOD_CAPABILITY).ifPresent(oldCap ->
                    clone.getCapability(BodyModificationProvider.BODY_MOD_CAPABILITY).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        if (event.isWasDeath()) {
                            newCap.setCombatLockUntilGameTime(0L);
                        }
                    })
            );
        } finally {
            original.invalidateCaps();
        }
    }
}
