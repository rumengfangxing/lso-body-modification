package com.lsobodymod.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Implemented by prosthetic or organ {@link net.minecraft.world.item.Item}s that provide
 * custom active skills or react to buff-toggle state changes without adding extra keybinds.
 */
public interface IBodyModSkillProvider {
    /**
     * Attempts to execute this component's active skill when {@code active_trigger} is pressed.
     *
     * @param player        the server player
     * @param cap           player body modification capability
     * @param stack         the installed prosthetic or organ stack
     * @param limbSlot      non-null when mounted as a prosthetic
     * @param interfaceSlot non-null when mounted as an organ
     * @return cooldown ticks (&gt; 0) if the skill fired and consumed resources; 0 if not applicable or failed
     */
    default int triggerActiveSkill(ServerPlayer player,
                                   IBodyModificationCapability cap,
                                   ItemStack stack,
                                   @Nullable ProstheticSlot limbSlot,
                                   @Nullable InterfaceSlot interfaceSlot) {
        return 0;
    }

    /**
     * Optional hook invoked when {@code buff_toggle} flips state.
     */
    default void onBuffToggleChanged(ServerPlayer player,
                                     IBodyModificationCapability cap,
                                     ItemStack stack,
                                     boolean active,
                                     @Nullable ProstheticSlot limbSlot,
                                     @Nullable InterfaceSlot interfaceSlot) {
    }
}
