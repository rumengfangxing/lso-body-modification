package com.lsobodymod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Endgame FE mechanical core ({@code electric_drive_core} primary or {@code soul_electric_sub_core} secondary).
 * Exposes {@link ForgeCapabilities#ENERGY} in item form and supports inventory right-click charging
 * with FE batteries or Redstone.
 */
public class ElectricCoreItem extends MechCoreItem {
    public static final String TAG_STORED_FE = "lsobodymod_fe";

    private final boolean secondary;
    private final int baseMaxFe;
    private final String descTooltipKey;

    public ElectricCoreItem(Properties properties, int tier, boolean secondary, int baseMaxFe, String descTooltipKey) {
        super(properties, tier);
        this.secondary = secondary;
        this.baseMaxFe = Math.max(1000, baseMaxFe);
        this.descTooltipKey = descTooltipKey;
    }

    public boolean isSecondary() {
        return secondary;
    }

    public int getBaseMaxFe() {
        return baseMaxFe;
    }

    public static int getStoredFe(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || stack.getTag() == null) {
            return 0;
        }
        return Math.max(0, stack.getTag().getInt(TAG_STORED_FE));
    }

    public static void setStoredFe(ItemStack stack, int fe, int maxFe) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        int clamped = Math.max(0, Math.min(Math.max(1, maxFe), fe));
        stack.getOrCreateTag().putInt(TAG_STORED_FE, clamped);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new ItemEnergyProvider(stack, baseMaxFe);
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
        int current = getStoredFe(coreStack);
        int free = Math.max(0, baseMaxFe - current);
        if (free <= 0) {
            return false;
        }

        // 1. External FE battery / capacitor item
        IEnergyStorage otherEnergy = otherStack.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
        if (otherEnergy != null && otherEnergy.canExtract()) {
            int extracted = otherEnergy.extractEnergy(Math.min(4000, free), false);
            if (extracted > 0) {
                setStoredFe(coreStack, current + extracted, baseMaxFe);
                player.playSound(SoundEvents.BEACON_POWER_SELECT, 0.45f, 1.5f);
                return true;
            }
        }

        // 2. Redstone / Redstone Block emergency charge
        int gain = 0;
        if (otherStack.is(Items.REDSTONE)) {
            gain = 250;
        } else if (otherStack.is(Items.REDSTONE_BLOCK)) {
            gain = 2500;
        }
        if (gain > 0) {
            otherStack.shrink(1);
            if (otherStack.isEmpty()) {
                access.set(ItemStack.EMPTY);
            }
            setStoredFe(coreStack, current + gain, baseMaxFe);
            player.playSound(SoundEvents.BEACON_POWER_SELECT, 0.45f, 1.4f);
            return true;
        }

        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable(descTooltipKey).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.electric_core.fe",
                getStoredFe(stack),
                baseMaxFe
        ).withStyle(ChatFormatting.DARK_AQUA));
    }

    private static final class ItemEnergyProvider implements ICapabilityProvider, IEnergyStorage {
        private final ItemStack stack;
        private final int capacity;
        private final LazyOptional<IEnergyStorage> holder = LazyOptional.of(() -> this);

        private ItemEnergyProvider(ItemStack stack, int capacity) {
            this.stack = stack;
            this.capacity = capacity;
        }

        @Override
        public @Nonnull <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
            return cap == ForgeCapabilities.ENERGY ? holder.cast() : LazyOptional.empty();
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (maxReceive <= 0) {
                return 0;
            }
            int cur = getStoredFe(stack);
            int accepted = Math.min(capacity - cur, Math.min(2000, maxReceive));
            if (accepted > 0 && !simulate) {
                setStoredFe(stack, cur + accepted, capacity);
            }
            return Math.max(0, accepted);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            if (maxExtract <= 0) {
                return 0;
            }
            int cur = getStoredFe(stack);
            int extracted = Math.min(cur, Math.min(2000, maxExtract));
            if (extracted > 0 && !simulate) {
                setStoredFe(stack, cur - extracted, capacity);
            }
            return Math.max(0, extracted);
        }

        @Override
        public int getEnergyStored() {
            return getStoredFe(stack);
        }

        @Override
        public int getMaxEnergyStored() {
            return capacity;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
