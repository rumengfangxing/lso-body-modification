package com.lsobodymod.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * Implemented by combat alien-hand prosthetics (Sprint B heavy weapons, Sprint C arc claw, Bio claw)
 * to delegate offhand right-click / charge / channel actions through {@code BoundAlienHandItem}
 * and melee left-click procs through {@code UpperLimbWeaponHandler}.
 */
public interface IAlienHandWeapon {
    default int getAlienUseDuration(ItemStack prostheticStack) {
        return 0;
    }

    default UseAnim getAlienUseAnim(ItemStack prostheticStack) {
        return UseAnim.NONE;
    }

    default InteractionResultHolder<ItemStack> onAlienRightClick(Level level,
                                                               Player player,
                                                               InteractionHand hand,
                                                               ItemStack boundStack,
                                                               ProstheticSlot handSlot,
                                                               ItemStack prostheticStack) {
        return InteractionResultHolder.pass(boundStack);
    }

    default void onAlienUseTick(Level level,
                                LivingEntity living,
                                ItemStack boundStack,
                                ProstheticSlot handSlot,
                                ItemStack prostheticStack,
                                int remainingUseDuration) {
    }

    default void onAlienReleaseUsing(ItemStack boundStack,
                                     Level level,
                                     LivingEntity living,
                                     ProstheticSlot handSlot,
                                     ItemStack prostheticStack,
                                     int timeLeft) {
    }

    default void onAlienMeleeHit(ServerPlayer player,
                                 LivingEntity target,
                                 IBodyModificationCapability cap,
                                 ProstheticSlot handSlot,
                                 ItemStack prostheticStack,
                                 LivingHurtEvent event) {
    }
}
