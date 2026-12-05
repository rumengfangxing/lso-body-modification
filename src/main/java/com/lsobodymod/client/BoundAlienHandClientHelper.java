package com.lsobodymod.client;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.BoundAlienHandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * Client-only durability/stability bar helper for {@link BoundAlienHandItem}
 * so the common item class remains free of {@code net.minecraft.client.*} imports.
 */
@OnlyIn(Dist.CLIENT)
public final class BoundAlienHandClientHelper {
    private static final int MECH_BAR_COLOR = 0xFFB833;
    private static final int MECH_BAR_LOW_COLOR = 0xFF3333;
    private static final int BIO_BAR_COLOR = 0x33D6CC;
    private static final int BIO_BAR_LOW_COLOR = 0xE62E5C;

    private BoundAlienHandClientHelper() {
    }

    @Nullable
    private static LimbState resolveBoundHandState(ItemStack stack) {
        Player player = Minecraft.getInstance().player;
        if (player == null || !BoundAlienHandItem.isBoundAlienHand(stack)) {
            return null;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return null;
        }
        ProstheticSlot preferred = null;
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            String side = tag.getString(BoundAlienHandItem.TAG_SOURCE_SIDE);
            if ("LEFT".equalsIgnoreCase(side)) {
                preferred = ProstheticSlot.LEFT_HAND;
            } else if ("RIGHT".equalsIgnoreCase(side)) {
                preferred = ProstheticSlot.RIGHT_HAND;
            }
        }
        if (preferred != null) {
            LimbState state = cap.getLimbState(preferred);
            if (!state.isAmputated() && !state.getProstheticStack().isEmpty()) {
                return state;
            }
        }
        Item sourceItem = BoundAlienHandItem.resolveSourceItem(stack);
        if (sourceItem != null) {
            for (ProstheticSlot slot : new ProstheticSlot[]{ProstheticSlot.LEFT_HAND, ProstheticSlot.RIGHT_HAND}) {
                LimbState state = cap.getLimbState(slot);
                if (!state.isAmputated() && state.getProstheticStack().is(sourceItem)) {
                    return state;
                }
            }
        }
        return null;
    }

    public static boolean isBarVisible(ItemStack stack) {
        LimbState state = resolveBoundHandState(stack);
        if (state == null) {
            return false;
        }
        if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            return state.getMaxStructuralDurability() > 0.0f
                    && state.getStructuralDurability() < state.getMaxStructuralDurability() - 0.01f;
        }
        if (state.getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
            return state.getStability() < 99.5f;
        }
        return false;
    }

    public static int getBarWidth(ItemStack stack) {
        LimbState state = resolveBoundHandState(stack);
        if (state == null) {
            return 0;
        }
        float ratio = computeBarRatio(state);
        return Math.round(13.0f * Mth.clamp(ratio, 0.0f, 1.0f));
    }

    public static int getBarColor(ItemStack stack) {
        LimbState state = resolveBoundHandState(stack);
        if (state == null) {
            return MECH_BAR_COLOR;
        }
        float ratio = computeBarRatio(state);
        if (state.getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
            return ratio < 0.25f ? BIO_BAR_LOW_COLOR : BIO_BAR_COLOR;
        }
        return ratio < 0.25f ? MECH_BAR_LOW_COLOR : MECH_BAR_COLOR;
    }

    private static float computeBarRatio(LimbState state) {
        if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            float max = state.getMaxStructuralDurability();
            return max > 0.0f ? Mth.clamp(state.getStructuralDurability() / max, 0.0f, 1.0f) : 1.0f;
        }
        if (state.getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
            return Mth.clamp(state.getStability() / 100.0f, 0.0f, 1.0f);
        }
        return 1.0f;
    }
}
