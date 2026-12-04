package com.lsobodymod.item;

import com.lsobodymod.data.CraftedProstheticMaterialManager;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Modular crafted mechanical prosthetic whose material is stored in NBT ({@code lsobodymod_material})
 * and resolved via {@link CraftedProstheticMaterialManager}.
 */
public class CraftedProstheticItem extends Item {
    public static final String TAG_MATERIAL = "lsobodymod_material";
    public static final String DEFAULT_MATERIAL = "create:andesite_alloy";

    public CraftedProstheticItem(Properties properties) {
        super(properties);
    }

    public static String getMaterialId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return DEFAULT_MATERIAL;
        }
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_MATERIAL)) {
            String mat = tag.getString(TAG_MATERIAL);
            if (!mat.isBlank()) {
                return mat;
            }
        }
        return DEFAULT_MATERIAL;
    }

    public static void setMaterialId(ItemStack stack, String materialId) {
        if (stack == null || stack.isEmpty() || materialId == null || materialId.isBlank()) {
            return;
        }
        stack.getOrCreateTag().putString(TAG_MATERIAL, materialId);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String matId = getMaterialId(stack);
        tooltip.add(Component.translatable("tooltip.lsobodymod.material", matId).withStyle(ChatFormatting.GRAY));
        var mat = CraftedProstheticMaterialManager.get(matId);
        if (mat != null && mat.scaling() != null) {
            tooltip.add(Component.translatable("tooltip.lsobodymod.material_scaling",
                    String.format("%.0f", mat.scaling().baseDurability()),
                    String.format("%.2f", mat.scaling().kMod()),
                    String.format("%.2f", mat.scaling().kHp()))
                    .withStyle(ChatFormatting.DARK_AQUA));
            tooltip.add(Component.translatable("tooltip.lsobodymod.material_combat",
                    String.format("%.1f", mat.scaling().baseArmor()),
                    String.format("%.1f", mat.scaling().armorPerCoreEff()),
                    String.format("%+.2f", mat.scaling().attackSpeedBonus()))
                    .withStyle(ChatFormatting.BLUE));
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
