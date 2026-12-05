package com.lsobodymod.item;

import com.lsobodymod.api.IScaledMechProsthetic;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Dexterous mechanical hand prosthetic ({@code HAND} 巧手 — NOT an alien hand).
 * Passively extends block and entity reach dynamically via {@code GrowthFormulaHelper}
 * and consumes minor compressed air / core power on long-reach block interactions.
 */
public class TelescopicMechHandItem extends Item implements IScaledMechProsthetic {
    public TelescopicMechHandItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 165.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.40f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.25f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (1.0f + 0.5f * mechCoreEff) * (1.0f + 0.15f * rStress);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.telescopic_mech_hand").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(getBaseDurability(stack)),
                String.format("%.2f", getKMod(stack)),
                String.format("%.2f", getKHp(stack))
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
