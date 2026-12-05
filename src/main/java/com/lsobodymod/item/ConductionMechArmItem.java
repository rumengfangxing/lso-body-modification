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
 * Advanced mechanical prosthetic arm ({@code andesite_mech_arm}, {@code brass_mech_arm})
 * with open {@code SHOULDER}/{@code FOREARM} interface slots, higher SU conduction efficiency,
 * and dynamic durability/armor/attack-speed growth.
 */
public class ConductionMechArmItem extends Item implements IScaledMechProsthetic {
    private final float baseDurability;
    private final float kMod;
    private final float kHp;
    private final float baseArmor;
    private final float armorPerCoreEff;
    private final float baseAttackSpeed;
    private final float conductionEfficiency;
    private final String tooltipKey;

    public ConductionMechArmItem(Properties properties,
                                 float baseDurability,
                                 float kMod,
                                 float kHp,
                                 float baseArmor,
                                 float armorPerCoreEff,
                                 float baseAttackSpeed,
                                 float conductionEfficiency,
                                 String tooltipKey) {
        super(properties);
        this.baseDurability = baseDurability;
        this.kMod = kMod;
        this.kHp = kHp;
        this.baseArmor = baseArmor;
        this.armorPerCoreEff = armorPerCoreEff;
        this.baseAttackSpeed = baseAttackSpeed;
        this.conductionEfficiency = conductionEfficiency;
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
        return (baseArmor + armorPerCoreEff * mechCoreEff) * (1.0f + 0.2f * rStress);
    }

    @Override
    public float getAttackSpeedBonus(ItemStack stack, float mechCoreEff, float rStress) {
        if (baseAttackSpeed <= 0.0f) {
            return 0.0f;
        }
        return baseAttackSpeed * (1.0f + 0.35f * rStress);
    }

    @Override
    public float getArmConductionEfficiency(ItemStack stack) {
        return conductionEfficiency;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.mech_arm.conduction",
                Math.round(conductionEfficiency * 100.0f)
        ).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(baseDurability),
                String.format("%.2f", kMod),
                String.format("%.2f", kHp)
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
