package com.lsobodymod.recipe;

import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.item.BioStabilizerSerumItem;
import com.lsobodymod.registry.ModRecipes;
import com.lsobodymod.registry.ModTags;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Shapeless 2-ingredient crafting recipe that purifies any unpurified {@link ModTags.Items#ORGANS_BIO}
 * item when combined with any {@link ModTags.Items#BIO_STABILIZERS} serum (returning empty bottle/vial).
 */
public class BioOrganPurificationRecipe extends CustomRecipe {
    public BioOrganPurificationRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        ItemStack organ = ItemStack.EMPTY;
        ItemStack stabilizer = ItemStack.EMPTY;
        int nonEmpty = 0;

        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            nonEmpty++;
            if (nonEmpty > 2) {
                return false;
            }
            if (stack.is(ModTags.Items.ORGANS_BIO) && !BioOrganItem.isPurified(stack) && organ.isEmpty()) {
                organ = stack;
            } else if (BioStabilizerSerumItem.isStabilizer(stack) && stabilizer.isEmpty()) {
                stabilizer = stack;
            } else {
                return false;
            }
        }
        return !organ.isEmpty() && !stabilizer.isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty() && stack.is(ModTags.Items.ORGANS_BIO) && !BioOrganItem.isPurified(stack)) {
                ItemStack result = stack.copy();
                result.setCount(1);
                BioOrganItem.setPurified(result, true);
                return result;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (BioStabilizerSerumItem.isStabilizer(stack)) {
                remaining.set(i, BioStabilizerSerumItem.getContainerRemainder(stack));
            } else if (stack.hasCraftingRemainingItem()) {
                remaining.set(i, stack.getCraftingRemainingItem());
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.BIO_ORGAN_PURIFICATION.get();
    }
}
