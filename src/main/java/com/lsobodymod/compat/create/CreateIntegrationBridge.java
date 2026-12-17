package com.lsobodymod.compat.create;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Zero-hard-dependency reflection bridge for Create integration:
 * backtank air charging, Engineering Eye goggles predicate, and single-slot processing recipes.
 */
public final class CreateIntegrationBridge {
    public static final String CREATE_MODID = "create";

    private static final String[] SINGLE_SLOT_RECIPE_TYPES = {
            "PRESSING",
            "CUTTING",
            "MILLING",
            "SANDPAPER_POLISHING",
            "CRUSHING"
    };

    private static volatile boolean backtankResolved = false;
    private static volatile Class<?> backtankItemClass;
    private static volatile Method getAllWithAirMethod;
    private static volatile Method maxAirMethod;

    private static volatile boolean gogglesResolved = false;
    private static volatile Method addIsWearingPredicateMethod;

    private static volatile boolean recipeTypesResolved = false;
    private static volatile List<NamedRecipeType> resolvedRecipeTypes = Collections.emptyList();

    private static volatile boolean rollResultsResolved = false;
    private static volatile Class<?> processingRecipeClass;
    private static volatile Method rollResultsMethod;

    private static volatile boolean warnedReflectionFailure = false;

    private record NamedRecipeType(String name, RecipeType<?> type) {
    }

    public record SingleSlotMatch(String typeName, Recipe<?> recipe, ItemStack previewResult) {
    }

    private CreateIntegrationBridge() {
    }

    public static boolean isCreateLoaded() {
        return ModList.get().isLoaded(CREATE_MODID);
    }

    /**
     * Charges the worn Create Backtank (including empty {@code Air == 0} backtanks via
     * {@code BacktankItem.getWornBy}) with up to {@code amount} air.
     *
     * @return true if any air was added to a worn backtank
     */
    public static boolean chargeWornBacktank(ServerPlayer player, float amount) {
        if (player == null || !Float.isFinite(amount) || amount <= 0.0f || !isCreateLoaded()) {
            return false;
        }
        resolveBacktankMethods();
        if (maxAirMethod == null) {
            return false;
        }
        try {
            ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
            if (!chest.isEmpty() && isBacktankStack(chest) && addAirToBacktank(chest, amount)) {
                return true;
            }
            if (getAllWithAirMethod != null) {
                Object listObj = getAllWithAirMethod.invoke(null, player);
                if (listObj instanceof List<?> stacks) {
                    for (Object obj : stacks) {
                        if (obj instanceof ItemStack stack && !stack.isEmpty() && addAirToBacktank(stack, amount)) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            warnOnce("Failed to charge Create backtank via reflection", t);
        }
        return false;
    }

    /**
     * Drains up to {@code maxDrain} air from a worn Create Backtank.
     *
     * @return actual air drained (&ge; 0)
     */
    public static float drainWornBacktank(ServerPlayer player, float maxDrain) {
        if (player == null || !Float.isFinite(maxDrain) || maxDrain <= 0.0f || !isCreateLoaded()) {
            return 0.0f;
        }
        resolveBacktankMethods();
        if (maxAirMethod == null) {
            return 0.0f;
        }
        try {
            ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
            if (!chest.isEmpty() && isBacktankStack(chest)) {
                float drained = takeAirFromBacktank(chest, maxDrain);
                if (drained > 0.0f) {
                    return drained;
                }
            }
            if (getAllWithAirMethod != null) {
                Object listObj = getAllWithAirMethod.invoke(null, player);
                if (listObj instanceof List<?> stacks) {
                    for (Object obj : stacks) {
                        if (obj instanceof ItemStack stack && !stack.isEmpty()) {
                            float drained = takeAirFromBacktank(stack, maxDrain);
                            if (drained > 0.0f) {
                                return drained;
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            warnOnce("Failed to drain Create backtank via reflection", t);
        }
        return 0.0f;
    }

    private static float takeAirFromBacktank(ItemStack stack, float maxDrain) {
        if (!stack.hasTag() || stack.getTag() == null) {
            return 0.0f;
        }
        CompoundTag tag = stack.getTag();
        float currentAir = tag.getFloat("Air");
        if (!Float.isFinite(currentAir) || currentAir <= 0.0f) {
            return 0.0f;
        }
        float taken = Math.min(currentAir, maxDrain);
        tag.putFloat("Air", Math.max(0.0f, currentAir - taken));
        return taken;
    }

    private static boolean addAirToBacktank(ItemStack stack, float amount) throws Throwable {
        int maxAir = ((Number) maxAirMethod.invoke(null, stack)).intValue();
        if (maxAir <= 0) {
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag();
        float currentAir = tag.getFloat("Air");
        if (currentAir < maxAir) {
            float nextAir = Math.min((float) maxAir, currentAir + amount);
            tag.putFloat("Air", nextAir);
            return true;
        }
        return false;
    }

    /**
     * Registers a predicate with Create's {@code GogglesItem.addIsWearingPredicate} so an
     * installed Engineering Eye acts as Engineer's Goggles.
     */
    public static void registerEngineeringEyeGoggles(Predicate<Player> predicate) {
        if (predicate == null || !isCreateLoaded()) {
            return;
        }
        resolveGogglesMethod();
        if (addIsWearingPredicateMethod == null) {
            return;
        }
        try {
            addIsWearingPredicateMethod.invoke(null, predicate);
        } catch (Throwable t) {
            warnOnce("Failed to register Create goggles predicate via reflection", t);
        }
    }

    /**
     * Finds all Create single-slot processing recipes ({@code PRESSING}, {@code CUTTING},
     * {@code MILLING}, {@code SANDPAPER_POLISHING}, {@code CRUSHING}) matching {@code input}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<SingleSlotMatch> findSingleSlotRecipes(ItemStack input, Level level) {
        if (input == null || input.isEmpty() || level == null || !isCreateLoaded()) {
            return Collections.emptyList();
        }
        resolveRecipeTypes();
        if (resolvedRecipeTypes.isEmpty()) {
            return Collections.emptyList();
        }

        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, input.copyWithCount(1));
        RecipeWrapper wrapper = new RecipeWrapper(handler);

        List<SingleSlotMatch> matches = new ArrayList<>();
        for (NamedRecipeType entry : resolvedRecipeTypes) {
            try {
                Container queryContainer = wrapper;
                if ("SANDPAPER_POLISHING".equals(entry.name())) {
                    // SandPaperPolishingRecipe requires its own SandPaperInv subclass; instantiate via reflection if present.
                    try {
                        Class<?> spInvClass = Class.forName("com.simibubi.create.content.equipment.sandPaper.SandPaperPolishingRecipe$SandPaperInv");
                        queryContainer = (Container) spInvClass.getConstructor(ItemStack.class).newInstance(input.copyWithCount(1));
                    } catch (Throwable ignored) {
                        continue;
                    }
                }
                List<Recipe<Container>> found = level.getRecipeManager()
                        .getRecipesFor((RecipeType) entry.type(), queryContainer, level);
                for (Recipe<Container> recipe : found) {
                    ItemStack result = recipe.getResultItem(level.registryAccess()).copy();
                    if (result.isEmpty()) {
                        result = recipe.assemble(queryContainer, level.registryAccess());
                    }
                    if (!result.isEmpty()) {
                        matches.add(new SingleSlotMatch(entry.name(), recipe, result));
                    }
                }
            } catch (Throwable t) {
                warnOnce("Error querying Create recipe type " + entry.name(), t);
            }
        }
        return matches;
    }

    /**
     * Processes one unit of {@code input} using the {@code recipeIndex}-th matching Create single-slot recipe
     * and returns all rolled outputs (primary + probabilistic byproducts via {@code ProcessingRecipe#rollResults()}).
     */
    @SuppressWarnings("unchecked")
    public static List<ItemStack> processSingleSlotResults(ItemStack input, Level level, int recipeIndex) {
        List<SingleSlotMatch> matches = findSingleSlotRecipes(input, level);
        if (matches.isEmpty()) {
            return Collections.emptyList();
        }
        int idx = Math.floorMod(recipeIndex, matches.size());
        SingleSlotMatch selected = matches.get(idx);
        Recipe<?> recipe = selected.recipe();

        resolveRollResultsMethod();
        if (processingRecipeClass != null && rollResultsMethod != null && processingRecipeClass.isInstance(recipe)) {
            try {
                Object rolled = rollResultsMethod.invoke(recipe);
                if (rolled instanceof List<?> rawList) {
                    List<ItemStack> outputs = new ArrayList<>();
                    for (Object obj : rawList) {
                        if (obj instanceof ItemStack stack && !stack.isEmpty()) {
                            outputs.add(stack.copy());
                        }
                    }
                    // Preserve probabilistic empty rolls without falling back to previewResult.
                    return outputs;
                }
            } catch (Throwable t) {
                warnOnce("Failed to invoke Create ProcessingRecipe#rollResults()", t);
            }
        }

        ItemStack fallback = selected.previewResult().copy();
        return fallback.isEmpty() ? Collections.emptyList() : List.of(fallback);
    }

    /**
     * Convenience wrapper returning the primary output from {@link #processSingleSlotResults}.
     */
    public static ItemStack processSingleSlot(ItemStack input, Level level, int recipeIndex) {
        List<ItemStack> results = processSingleSlotResults(input, level, recipeIndex);
        return results.isEmpty() ? ItemStack.EMPTY : results.get(0);
    }

    private static final java.util.Set<String> WARNED_KEYS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void warnOnce(String message, Throwable t) {
        if (WARNED_KEYS.add(message)) {
            LSOBodyMod.LOGGER.warn("[CreateIntegrationBridge] {}: {}", message, t.getMessage());
        }
    }

    private static void resolveBacktankMethods() {
        if (backtankResolved) {
            return;
        }
        synchronized (CreateIntegrationBridge.class) {
            if (backtankResolved) {
                return;
            }
            try {
                backtankItemClass = Class.forName(
                        "com.simibubi.create.content.equipment.armor.BacktankItem",
                        false,
                        CreateIntegrationBridge.class.getClassLoader()
                );
            } catch (Throwable ignored) {
                backtankItemClass = null;
            }
            try {
                Class<?> utilClass = Class.forName(
                        "com.simibubi.create.content.equipment.armor.BacktankUtil",
                        false,
                        CreateIntegrationBridge.class.getClassLoader()
                );
                getAllWithAirMethod = utilClass.getMethod("getAllWithAir", LivingEntity.class);
                maxAirMethod = utilClass.getMethod("maxAir", ItemStack.class);
            } catch (Throwable t) {
                getAllWithAirMethod = null;
                maxAirMethod = null;
            }
            backtankResolved = true;
        }
    }

    public static boolean isBacktankStack(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && backtankItemClass != null
                && backtankItemClass.isInstance(stack.getItem());
    }

    private static void resolveGogglesMethod() {
        if (gogglesResolved) {
            return;
        }
        synchronized (CreateIntegrationBridge.class) {
            if (gogglesResolved) {
                return;
            }
            try {
                Class<?> gogglesClass = Class.forName(
                        "com.simibubi.create.content.equipment.goggles.GogglesItem",
                        false,
                        CreateIntegrationBridge.class.getClassLoader()
                );
                addIsWearingPredicateMethod = gogglesClass.getMethod("addIsWearingPredicate", Predicate.class);
            } catch (Throwable t) {
                addIsWearingPredicateMethod = null;
            }
            gogglesResolved = true;
        }
    }

    private static void resolveRollResultsMethod() {
        if (rollResultsResolved) {
            return;
        }
        synchronized (CreateIntegrationBridge.class) {
            if (rollResultsResolved) {
                return;
            }
            try {
                processingRecipeClass = Class.forName(
                        "com.simibubi.create.content.processing.recipe.ProcessingRecipe",
                        false,
                        CreateIntegrationBridge.class.getClassLoader()
                );
                rollResultsMethod = processingRecipeClass.getMethod("rollResults");
            } catch (Throwable t) {
                processingRecipeClass = null;
                rollResultsMethod = null;
            }
            rollResultsResolved = true;
        }
    }

    private static void resolveRecipeTypes() {
        if (recipeTypesResolved) {
            return;
        }
        synchronized (CreateIntegrationBridge.class) {
            if (recipeTypesResolved) {
                return;
            }
            List<NamedRecipeType> list = new ArrayList<>();
            try {
                Class<?> allRecipeTypesClass = Class.forName(
                        "com.simibubi.create.AllRecipeTypes",
                        false,
                        CreateIntegrationBridge.class.getClassLoader()
                );
                Method getTypeMethod = allRecipeTypesClass.getMethod("getType");
                for (String name : SINGLE_SLOT_RECIPE_TYPES) {
                    try {
                        @SuppressWarnings({"unchecked", "rawtypes"})
                        Enum<?> enumVal = Enum.valueOf((Class<Enum>) allRecipeTypesClass, name);
                        Object typeObj = getTypeMethod.invoke(enumVal);
                        if (typeObj instanceof RecipeType<?> recipeType) {
                            list.add(new NamedRecipeType(name, recipeType));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable t) {
                warnOnce("Create AllRecipeTypes not available", t);
            }
            resolvedRecipeTypes = Collections.unmodifiableList(list);
            recipeTypesResolved = true;
        }
    }
}
