package com.lsobodymod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Endgame FE evolution of {@link EngineeringEyeItem}:
 * inherits Create Goggles overlay and adds auto darkness night-vision plus client-local
 * Friend-or-Foe entity outline highlighting.
 */
public class TacticalScannerVisorItem extends EngineeringEyeItem {
    public TacticalScannerVisorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.tactical_scanner_visor").withStyle(ChatFormatting.LIGHT_PURPLE));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
