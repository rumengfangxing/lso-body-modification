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
 * Formal biological prosthetic limbs ({@code bio_prosthetic_arm}, {@code bio_prosthetic_hand},
 * {@code bio_prosthetic_leg}, {@code bio_prosthetic_foot}).
 * Note: {@code bio_prosthetic_hand} is a dexterous hand (distinct from {@code alien_claw_hand}).
 */
public class BioProstheticItem extends Item {
    public enum LimbRole {
        ARM,
        DEXTEROUS_HAND,
        LEG,
        FOOT
    }

    private final LimbRole role;
    private final String tooltipKey;

    public BioProstheticItem(Properties properties, LimbRole role, String tooltipKey) {
        super(properties);
        this.role = role;
        this.tooltipKey = tooltipKey;
    }

    public LimbRole getRole() {
        return role;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.DARK_GREEN));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
