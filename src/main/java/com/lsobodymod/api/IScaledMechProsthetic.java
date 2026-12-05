package com.lsobodymod.api;

import net.minecraft.world.item.ItemStack;

/**
 * Implemented by custom mechanical prosthetics whose structural durability, armor,
 * attack speed, and SU conduction scale dynamically via {@link com.lsobodymod.logic.GrowthFormulaHelper}.
 */
public interface IScaledMechProsthetic {
    float getBaseDurability(ItemStack stack);

    float getKMod(ItemStack stack);

    float getKHp(ItemStack stack);

    default float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return 0.0f;
    }

    default float getAttackSpeedBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return 0.0f;
    }

    /**
     * Returns the arm SU conduction multiplier when this item is installed in an arm slot
     * ({@code LEFT_ARM} / {@code RIGHT_ARM}).
     */
    default float getArmConductionEfficiency(ItemStack stack) {
        return 1.0f;
    }
}
