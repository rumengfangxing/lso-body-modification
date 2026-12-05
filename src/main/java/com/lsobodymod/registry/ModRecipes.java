package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.recipe.BioOrganPurificationRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom crafting recipe serializers for {@link LSOBodyMod}.
 */
public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, LSOBodyMod.MODID);

    public static final RegistryObject<RecipeSerializer<BioOrganPurificationRecipe>> BIO_ORGAN_PURIFICATION =
            RECIPE_SERIALIZERS.register(
                    "bio_organ_purification",
                    () -> new SimpleCraftingRecipeSerializer<>(BioOrganPurificationRecipe::new)
            );

    private ModRecipes() {
    }

    public static void register(IEventBus modEventBus) {
        RECIPE_SERIALIZERS.register(modEventBus);
    }
}
