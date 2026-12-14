package com.lsobodymod.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;

/**
 * Public behavior extension hook for any prosthetic, organ, or interface registered through
 * {@link BodyModApi#registerPartBehavior(ResourceLocation, IBodyPartBehavior)}.
 * <p>
 * External mods (such as Fungal CoreMods or custom cyberware addons) implement this interface
 * to add custom organs, prosthetics, auxiliary manipulation arms, passive ticks, active skills,
 * and track-specific compatibility rules without modifying {@code lsobodymod} internals.
 */
public interface IBodyPartBehavior {

    /**
     * Returns the owning {@link IBodyTrackDefinition} ID for GUI theming and categorization.
     */
    ResourceLocation getTrackId();

    /**
     * Capabilities provided by this part while installed and active (e.g. {@link BodyCapability#FINE_MANIPULATION}
     * for a shoulder auxiliary arm or neural tendril).
     */
    default Set<BodyCapability> getProvidedCapabilities(@Nullable Player player,
                                                        @Nullable IBodyModificationCapability cap,
                                                        @Nullable ProstheticSlot limbSlot,
                                                        @Nullable InterfaceSlot interfaceSlot,
                                                        ItemStack stack) {
        return Collections.emptySet();
    }

    /**
     * Optional override allowing an API-registered item to be installed in a prosthetic slot
     * even if it does not use standard built-in item classes.
     */
    default boolean canInstallInProstheticSlot(IBodyModificationCapability cap, ProstheticSlot slot, ItemStack stack) {
        return false;
    }

    /**
     * Optional override allowing an API-registered organ/module to be installed in an interface slot.
     */
    default boolean canInstallInInterfaceSlot(IBodyModificationCapability cap, InterfaceSlot slot, ItemStack stack) {
        return false;
    }

    /**
     * Called on the server immediately after this part is installed.
     */
    default void onInstalled(ServerPlayer player,
                             IBodyModificationCapability cap,
                             @Nullable ProstheticSlot limbSlot,
                             @Nullable InterfaceSlot interfaceSlot,
                             ItemStack stack) {
    }

    /**
     * Called on the server immediately after this part is stripped or removed.
     */
    default void onRemoved(ServerPlayer player,
                           IBodyModificationCapability cap,
                           @Nullable ProstheticSlot limbSlot,
                           @Nullable InterfaceSlot interfaceSlot,
                           ItemStack stack) {
    }

    /**
     * Called once per second (every 20 ticks) on the server while this part is active.
     */
    default void onServerSecondTick(ServerPlayer player,
                                    IBodyModificationCapability cap,
                                    @Nullable ProstheticSlot limbSlot,
                                    @Nullable InterfaceSlot interfaceSlot,
                                    ItemStack stack) {
    }

    /**
     * Invoked when the player triggers the active skill keybind.
     *
     * @return true if this behavior consumed the skill activation
     */
    default boolean onActiveSkill(ServerPlayer player,
                                  IBodyModificationCapability cap,
                                  @Nullable ProstheticSlot limbSlot,
                                  @Nullable InterfaceSlot interfaceSlot,
                                  ItemStack stack) {
        return false;
    }

    /**
     * Multiplier applied to biological stability drain while this part is active (default 1.0).
     */
    default float getStabilityDrainMultiplier(IBodyModificationCapability cap, ItemStack stack) {
        return 1.0f;
    }
}
