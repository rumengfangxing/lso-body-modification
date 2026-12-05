package com.lsobodymod.item;

import com.lsobodymod.api.IScaledMechProsthetic;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Endgame FE-driven evolution of {@link ToolHandItem}:
 * inherits contextual drill/saw mining, whole-tree felling (expanded cap), and Create single-slot
 * processing (batch shift-click), running at overclocked speed using FE.
 */
public class OverclockedToolHandItem extends ToolHandItem implements IScaledMechProsthetic {
    public OverclockedToolHandItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 280.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.55f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.35f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (2.0f + 1.0f * mechCoreEff) * (1.0f + 0.25f * rStress);
    }

    @Override
    public float getAttackSpeedBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return 0.20f * (1.0f + 0.35f * rStress);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.overclocked_tool_hand").withStyle(ChatFormatting.LIGHT_PURPLE));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
