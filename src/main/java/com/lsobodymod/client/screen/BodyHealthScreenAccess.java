package com.lsobodymod.client.screen;

import net.minecraft.world.InteractionHand;

/**
 * Duck interface implemented by {@link com.lsobodymod.mixin.BodyHealthScreenMixin}
 * to expose LSO's private healing-item context when intercepting {@code BodyHealthScreen}.
 */
public interface BodyHealthScreenAccess {
    String lsobodymod$getItemRegistryName();

    InteractionHand lsobodymod$getHand();

    int lsobodymod$getHealingCharges();

    float lsobodymod$getHealingValue();

    int lsobodymod$getHealingTime();

    boolean lsobodymod$isConsumeItem();

    boolean lsobodymod$isApplyEffect();
}
