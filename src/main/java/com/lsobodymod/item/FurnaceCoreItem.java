package com.lsobodymod.item;

import com.lsobodymod.logic.FuelHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Advanced thermal mechanical core ({@code furnace_core} primary or {@code side_furnace_core} secondary).
 * Accepts solid coal/burnables and liquid fuels (lava, diesel, bioethanol, etc.) via:
 * <ul>
 *     <li>Inventory cursor right-click on the item ({@link #overrideOtherStackedOnMe})</li>
 *     <li>Clicking the 4th energy status box in {@code PlayerLimbsScreen}</li>
 *     <li>Automatic fuel draw from an active implanted {@code copper_fluid_sac}</li>
 * </ul>
 */
public class FurnaceCoreItem extends MechCoreItem {
    public static final String TAG_STORED_ENERGY = "lsobodymod_energy";

    private final boolean secondary;
    private final float baseMaxEnergy;

    public FurnaceCoreItem(Properties properties, int tier, boolean secondary, float baseMaxEnergy) {
        super(properties, tier);
        this.secondary = secondary;
        this.baseMaxEnergy = Math.max(20.0f, baseMaxEnergy);
    }

    public boolean isSecondary() {
        return secondary;
    }

    public float getBaseMaxEnergy() {
        return baseMaxEnergy;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack coreStack,
                                            ItemStack otherStack,
                                            Slot slot,
                                            ClickAction action,
                                            Player player,
                                            SlotAccess access) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player) || otherStack.isEmpty()) {
            return false;
        }
        float maxItemCap = baseMaxEnergy * 1.5f;
        float current = getStoredEnergy(coreStack);
        if (current >= maxItemCap - 0.1f) {
            return false;
        }
        FuelHelper.FuelFeedResult feed = FuelHelper.tryExtractFuelFromStack(otherStack);
        if (!feed.consumed()) {
            return false;
        }

        if (feed.replaceWholeStack()) {
            access.set(feed.remainderStack());
        } else {
            otherStack.shrink(1);
            if (!feed.remainderStack().isEmpty()) {
                if (otherStack.isEmpty()) {
                    access.set(feed.remainderStack());
                } else {
                    player.getInventory().placeItemBackInInventory(feed.remainderStack());
                }
            }
        }

        float next = Math.min(maxItemCap, current + feed.energyUnits());
        coreStack.getOrCreateTag().putFloat(TAG_STORED_ENERGY, next);
        player.playSound(SoundEvents.FIRECHARGE_USE, 0.55f, 1.05f);
        return true;
    }

    public static float getStoredEnergy(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return 0.0f;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_STORED_ENERGY)) {
            return 0.0f;
        }
        float val = tag.getFloat(TAG_STORED_ENERGY);
        return Float.isFinite(val) ? Math.max(0.0f, val) : 0.0f;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable(
                secondary ? "tooltip.lsobodymod.side_furnace_core" : "tooltip.lsobodymod.furnace_core"
        ).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.furnace_core.feed_hint",
                Math.round(getStoredEnergy(stack)),
                Math.round(baseMaxEnergy)
        ).withStyle(ChatFormatting.DARK_AQUA));
    }
}
