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
 * Reusable mechanical organ item displaying localized description and optional stored energy charge.
 */
public class MechOrganItem extends Item {
    private final String tooltipKey;
    private final ChatFormatting color;
    private final boolean showStoredCharge;

    public MechOrganItem(Properties properties, String tooltipKey, ChatFormatting color, boolean showStoredCharge) {
        super(properties);
        this.tooltipKey = tooltipKey;
        this.color = color != null ? color : ChatFormatting.GOLD;
        this.showStoredCharge = showStoredCharge;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(color));
        if (showStoredCharge) {
            tooltip.add(Component.translatable(
                    "tooltip.lsobodymod.flywheel_accumulator.charge",
                    Math.round(FurnaceCoreItem.getStoredEnergy(stack))
            ).withStyle(ChatFormatting.DARK_AQUA));
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
