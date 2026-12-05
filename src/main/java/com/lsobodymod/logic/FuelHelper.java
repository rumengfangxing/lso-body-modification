package com.lsobodymod.logic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;

/**
 * Shared solid &amp; liquid fuel evaluation helpers for {@code furnace_core},
 * {@code side_furnace_core}, and {@code copper_fluid_sac} auto-feeding.
 */
public final class FuelHelper {
    public static final float LAVA_ENERGY_PER_MB = 0.08f;
    public static final float LIQUID_FUEL_ENERGY_PER_MB = 0.12f;

    public record FuelFeedResult(boolean consumed, float energyUnits, ItemStack remainderStack, boolean replaceWholeStack) {
        public static final FuelFeedResult NONE = new FuelFeedResult(false, 0.0f, ItemStack.EMPTY, false);
    }

    private FuelHelper() {
    }

    public static boolean isCombustibleFluid(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        if (fluid.getFluid().isSame(Fluids.LAVA)) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
        if (key == null) {
            return false;
        }
        String path = key.getPath().toLowerCase(Locale.ROOT);
        return path.contains("diesel")
                || path.contains("biodiesel")
                || path.contains("fuel")
                || path.contains("gasoline")
                || path.contains("bioethanol")
                || path.contains("crude_oil")
                || path.contains("kerosene")
                || path.contains("blaze");
    }

    public static float getFluidEnergyPerMb(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty() || !isCombustibleFluid(fluid)) {
            return 0.0f;
        }
        if (fluid.getFluid().isSame(Fluids.LAVA)) {
            return LAVA_ENERGY_PER_MB;
        }
        return LIQUID_FUEL_ENERGY_PER_MB;
    }

    /**
     * Attempts to extract 1 unit (or up to 1000 mB of combustible fluid) from a single item copy of {@code input}.
     * Checks {@link ForgeCapabilities#FLUID_HANDLER_ITEM} first so lava/diesel buckets do not double-count.
     */
    public static FuelFeedResult tryExtractFuelFromStack(ItemStack input) {
        if (input == null || input.isEmpty()) {
            return FuelFeedResult.NONE;
        }

        // 1. Fluid container path (buckets, tanks, jerrycans, diesel buckets, lava buckets)
        ItemStack singleCopy = input.copyWithCount(1);
        IFluidHandlerItem fluidHandler = singleCopy.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
        if (fluidHandler != null) {
            FluidStack sim = fluidHandler.drain(1000, IFluidHandler.FluidAction.SIMULATE);
            if (!sim.isEmpty() && isCombustibleFluid(sim)) {
                FluidStack drained = fluidHandler.drain(1000, IFluidHandler.FluidAction.EXECUTE);
                if (!drained.isEmpty()) {
                    float energy = drained.getAmount() * getFluidEnergyPerMb(drained);
                    if (energy > 0.0f) {
                        ItemStack container = fluidHandler.getContainer();
                        return new FuelFeedResult(true, energy, container, input.getCount() == 1);
                    }
                }
            }
        }

        // 2. Solid burnable fuel path (coal, charcoal, blaze rods, coal blocks, wood, etc.)
        int burnTime = ForgeHooks.getBurnTime(input, RecipeType.SMELTING);
        if (burnTime > 0) {
            float energy = Math.max(2.0f, burnTime / 40.0f);
            ItemStack remainder = input.hasCraftingRemainingItem()
                    ? input.getCraftingRemainingItem().copy()
                    : ItemStack.EMPTY;
            return new FuelFeedResult(true, energy, remainder, false);
        }

        return FuelFeedResult.NONE;
    }
}
