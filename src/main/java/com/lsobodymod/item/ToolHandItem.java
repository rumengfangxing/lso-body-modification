package com.lsobodymod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Mechanical alien-hand prosthetic that locks into the offhand as a bound contextual tool:
 * morphs into a drill/saw when mining and processes compatible mainhand items via Create recipes.
 */
public class ToolHandItem extends Item {
    public ToolHandItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.tool_hand.desc1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.lsobodymod.tool_hand.desc2").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
