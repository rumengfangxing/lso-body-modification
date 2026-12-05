package com.lsobodymod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Abdomen mechanical fluid reservoir ({@code LEFT_ABDOMEN} / {@code RIGHT_ABDOMEN}).
 * Supports item-form {@link ForgeCapabilities#FLUID_HANDLER_ITEM} (Create Spout / pipes / buckets / potions)
 * and implanted-form direct filling under a Create Spout plus passive water-cooling, extinguishing,
 * honey/milk cleansing, low-HP potion auto-injection, and furnace fuel auto-supply.
 */
public class CopperFluidSacItem extends Item {
    public static final int ITEM_CAPACITY_MB = 4000;
    public static final String TAG_FLUID = FluidHandlerItemStack.FLUID_NBT_KEY;

    public CopperFluidSacItem(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new FluidHandlerItemStack(stack, ITEM_CAPACITY_MB);
    }

    public static FluidStack getStoredFluid(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return FluidStack.EMPTY;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_FLUID)) {
            return FluidStack.EMPTY;
        }
        return FluidStack.loadFluidStackFromNBT(tag.getCompound(TAG_FLUID));
    }

    public static void setStoredFluid(ItemStack stack, FluidStack fluid) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (fluid == null || fluid.isEmpty()) {
            if (stack.hasTag()) {
                stack.getTag().remove(TAG_FLUID);
            }
            return;
        }
        CompoundTag fluidTag = new CompoundTag();
        fluid.writeToNBT(fluidTag);
        stack.getOrCreateTag().put(TAG_FLUID, fluidTag);
    }

    /**
     * Resolves a FluidStack from special vanilla containers (Potion, Honey Bottle, Milk Bucket)
     * or returns empty if {@code container} should be handled via standard {@link IFluidHandlerItem}.
     */
    public static SpecialFluidExtract tryExtractSpecialContainer(ItemStack container) {
        if (container == null || container.isEmpty()) {
            return SpecialFluidExtract.NONE;
        }
        if (container.getItem() instanceof PotionItem) {
            Fluid createPotion = ForgeRegistries.FLUIDS.getValue(new ResourceLocation("create", "potion"));
            Fluid targetFluid = (createPotion != null && createPotion != Fluids.EMPTY) ? createPotion : Fluids.WATER;
            FluidStack fs = new FluidStack(targetFluid, 250);
            if (container.hasTag() && container.getTag() != null) {
                CompoundTag src = container.getTag();
                CompoundTag dest = fs.getOrCreateTag();
                if (src.contains("Potion")) {
                    dest.putString("Potion", src.getString("Potion"));
                }
                if (src.contains("CustomPotionEffects")) {
                    dest.put("CustomPotionEffects", src.get("CustomPotionEffects").copy());
                }
                dest.putString("Bottle", "REGULAR");
            }
            return new SpecialFluidExtract(true, fs, new ItemStack(Items.GLASS_BOTTLE));
        }
        if (container.getItem() instanceof HoneyBottleItem) {
            Fluid honey = ForgeRegistries.FLUIDS.getValue(new ResourceLocation("create", "honey"));
            if (honey == null || honey == Fluids.EMPTY) {
                honey = Fluids.WATER;
            }
            FluidStack fs = new FluidStack(honey, 250);
            if (honey == Fluids.WATER) {
                fs.getOrCreateTag().putBoolean("lsobodymod_honey", true);
            }
            return new SpecialFluidExtract(true, fs, new ItemStack(Items.GLASS_BOTTLE));
        }
        if (container.getItem() instanceof MilkBucketItem) {
            Fluid milk = ForgeRegistries.FLUIDS.getValue(new ResourceLocation("forge", "milk"));
            if (milk == null || milk == Fluids.EMPTY) {
                milk = ForgeRegistries.FLUIDS.getValue(new ResourceLocation("minecraft", "milk"));
            }
            if (milk == null || milk == Fluids.EMPTY) {
                milk = Fluids.WATER;
            }
            FluidStack fs = new FluidStack(milk, 1000);
            if (milk == Fluids.WATER) {
                fs.getOrCreateTag().putBoolean("lsobodymod_milk", true);
            }
            return new SpecialFluidExtract(true, fs, new ItemStack(Items.BUCKET));
        }
        return SpecialFluidExtract.NONE;
    }

    public record SpecialFluidExtract(boolean matched, FluidStack fluid, ItemStack remainder) {
        public static final SpecialFluidExtract NONE = new SpecialFluidExtract(false, FluidStack.EMPTY, ItemStack.EMPTY);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack sacStack,
                                            ItemStack otherStack,
                                            Slot slot,
                                            ClickAction action,
                                            Player player,
                                            SlotAccess access) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player) || otherStack.isEmpty()) {
            return false;
        }
        IFluidHandlerItem sacHandler = sacStack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
        if (sacHandler == null) {
            return false;
        }

        // 1. Special vanilla containers (Potion / Honey Bottle / Milk Bucket)
        SpecialFluidExtract special = tryExtractSpecialContainer(otherStack);
        if (special.matched()) {
            int simFill = sacHandler.fill(special.fluid(), IFluidHandler.FluidAction.SIMULATE);
            if (simFill >= special.fluid().getAmount()) {
                sacHandler.fill(special.fluid(), IFluidHandler.FluidAction.EXECUTE);
                consumeAndReturnRemainder(otherStack, special.remainder(), player, access);
                player.playSound(SoundEvents.BOTTLE_EMPTY, 0.6f, 1.0f);
                return true;
            }
            return false;
        }

        // 2. Standard Forge IFluidHandlerItem (buckets, tanks, jerrycans)
        ItemStack singleCopy = otherStack.copyWithCount(1);
        IFluidHandlerItem otherHandler = singleCopy.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
        if (otherHandler == null) {
            return false;
        }

        // Try draining from cursor container into sac first
        FluidStack simDrain = otherHandler.drain(ITEM_CAPACITY_MB, IFluidHandler.FluidAction.SIMULATE);
        if (!simDrain.isEmpty()) {
            int canAccept = sacHandler.fill(simDrain, IFluidHandler.FluidAction.SIMULATE);
            if (canAccept > 0) {
                FluidStack actualDrained = otherHandler.drain(canAccept, IFluidHandler.FluidAction.EXECUTE);
                if (!actualDrained.isEmpty()) {
                    sacHandler.fill(actualDrained, IFluidHandler.FluidAction.EXECUTE);
                    consumeAndReturnRemainder(otherStack, otherHandler.getContainer(), player, access);
                    player.playSound(SoundEvents.BUCKET_EMPTY, 0.6f, 1.0f);
                    return true;
                }
            }
        }

        // Otherwise try draining from sac into empty cursor container (e.g. empty bucket)
        FluidStack sacFluid = sacHandler.getFluidInTank(0);
        if (!sacFluid.isEmpty()) {
            int canOtherAccept = otherHandler.fill(sacFluid.copy(), IFluidHandler.FluidAction.SIMULATE);
            if (canOtherAccept > 0) {
                FluidStack drainedFromSac = sacHandler.drain(canOtherAccept, IFluidHandler.FluidAction.EXECUTE);
                if (!drainedFromSac.isEmpty()) {
                    otherHandler.fill(drainedFromSac, IFluidHandler.FluidAction.EXECUTE);
                    consumeAndReturnRemainder(otherStack, otherHandler.getContainer(), player, access);
                    player.playSound(SoundEvents.BUCKET_FILL, 0.6f, 1.0f);
                    return true;
                }
            }
        }

        return false;
    }

    private static void consumeAndReturnRemainder(ItemStack otherStack,
                                                  ItemStack remainder,
                                                  Player player,
                                                  SlotAccess access) {
        if (otherStack.getCount() == 1) {
            access.set(remainder);
        } else {
            otherStack.shrink(1);
            if (!remainder.isEmpty()) {
                player.getInventory().placeItemBackInInventory(remainder);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FluidStack fluid = getStoredFluid(stack);
        if (fluid.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.lsobodymod.copper_fluid_sac.empty", ITEM_CAPACITY_MB)
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable(
                    "tooltip.lsobodymod.copper_fluid_sac.filled",
                    fluid.getDisplayName(),
                    fluid.getAmount(),
                    ITEM_CAPACITY_MB
            ).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.lsobodymod.copper_fluid_sac.desc").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
