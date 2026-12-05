package com.lsobodymod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Advanced pneumatic primary core ({@code CHEST}): generates 512 SU, stores/converts
 * compressed air into a protective gas shield that absorbs limb damage before durability,
 * and synergizes bidirectionally with worn Create Backtanks.
 */
public class PneumaticCoreItem extends MechCoreItem {
    private final float baseMaxEnergy;

    public PneumaticCoreItem(Properties properties, int tier, float baseMaxEnergy) {
        super(properties, tier);
        this.baseMaxEnergy = Math.max(20.0f, baseMaxEnergy);
    }

    public float getBaseMaxEnergy() {
        return baseMaxEnergy;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.lsobodymod.pneumatic_core").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.pneumatic_core.energy",
                Math.round(FurnaceCoreItem.getStoredEnergy(stack)),
                Math.round(baseMaxEnergy)
        ).withStyle(ChatFormatting.DARK_AQUA));
    }
}
