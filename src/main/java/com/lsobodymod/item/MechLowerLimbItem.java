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
 * Dynamically scaled mechanical lower-limb prosthetic ({@code LEG} or {@code FOOT})
 * implementing {@link IScaledMechProsthetic} for durability and armor scaling.
 */
public class MechLowerLimbItem extends Item implements IScaledMechProsthetic {
    private final float baseDurability;
    private final float kMod;
    private final float kHp;
    private final float baseArmor;
    private final float armorPerCoreEff;
    private final String tooltipKey;

    public MechLowerLimbItem(Properties properties,
                             float baseDurability,
                             float kMod,
                             float kHp,
                             float baseArmor,
                             float armorPerCoreEff,
                             String tooltipKey) {
        super(properties);
        this.baseDurability = baseDurability;
        this.kMod = kMod;
        this.kHp = kHp;
        this.baseArmor = baseArmor;
        this.armorPerCoreEff = armorPerCoreEff;
        this.tooltipKey = tooltipKey;
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return baseDurability;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return kMod;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return kHp;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (baseArmor + armorPerCoreEff * mechCoreEff) * (1.0f + 0.20f * rStress);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(baseDurability),
                String.format("%.2f", kMod),
                String.format("%.2f", kHp)
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
