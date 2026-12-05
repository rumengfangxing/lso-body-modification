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
 * Mechanical interface module enabling mechanical organ mounting in body slots.
 */
public class MechInterfaceItem extends Item {
    private final String tooltipKey;

    public MechInterfaceItem(Properties properties) {
        this(properties, "tooltip.lsobodymod.silk_tendon_interface");
    }

    public MechInterfaceItem(Properties properties, String tooltipKey) {
        super(properties);
        this.tooltipKey = tooltipKey != null ? tooltipKey : "tooltip.lsobodymod.silk_tendon_interface";
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.tooltipKey).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
