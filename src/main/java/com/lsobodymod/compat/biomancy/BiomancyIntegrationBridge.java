package com.lsobodymod.compat.biomancy;

import com.lsobodymod.registry.ModTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

/**
 * Soft-dependency integration bridge for Biomancy (and Create: Bio-Factory).
 * Provides nutrient recognition and stability restoration values using Biomancy items when installed,
 * with clean vanilla fallbacks (rotten flesh, bone meal, golden apple/glistering melon) when absent.
 */
public final class BiomancyIntegrationBridge {
    public static final String BIOMANCY_MODID = "biomancy";
    public static final String BIOFACTORY_MODID = "create_biofactory";
    public static final String BIOFACTORY_LEGACY_MODID = "biofactory";

    private static final Set<String> BIOMANCY_NUTRIENT_IDS = Set.of(
            "biomancy:nutrient_paste",
            "biomancy:nutrient_bar",
            "biomancy:living_flesh",
            "biomancy:flesh_bits",
            "biomancy:regenerative_fluid",
            "biomancy:healing_additive"
    );

    private BiomancyIntegrationBridge() {
    }

    public static boolean isBiomancyLoaded() {
        return ModList.get().isLoaded(BIOMANCY_MODID);
    }

    public static boolean isBioFactoryLoaded() {
        return ModList.get().isLoaded(BIOFACTORY_MODID) || ModList.get().isLoaded(BIOFACTORY_LEGACY_MODID);
    }

    /**
     * Returns the biological stability restoration amount granted by consuming one unit of {@code stack},
     * or {@code 0.0f} if the stack is not a valid Biomancy nutrient or vanilla fallback nutrient.
     */
    public static float getNutrientStabilityValue(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0f;
        }
        // Check explicit Biomancy and vanilla tiers BEFORE generic tag fallback so higher/lower tiers aren't flattened to 28.0f
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null && isBiomancyLoaded()) {
            String id = key.toString();
            if ("biomancy:nutrient_bar".equals(id) || "biomancy:regenerative_fluid".equals(id)) {
                return 35.0f;
            }
            if ("biomancy:nutrient_paste".equals(id) || "biomancy:living_flesh".equals(id)) {
                return 22.0f;
            }
            if (BIOMANCY_NUTRIENT_IDS.contains(id)) {
                return 16.0f;
            }
        }
        if (stack.is(Items.GLISTERING_MELON_SLICE)) {
            return 20.0f;
        }
        if (stack.is(Items.FERMENTED_SPIDER_EYE)) {
            return 15.0f;
        }
        if (stack.is(Items.ROTTEN_FLESH) || stack.is(Items.BONE_MEAL)) {
            return 8.0f;
        }
        if (stack.is(ModTags.Items.BIOMANCY_NUTRIENTS)) {
            return 28.0f;
        }
        return 0.0f;
    }

    /**
     * Attempts to consume one Biomancy nutrient (or vanilla fallback nutrient) from the player's inventory.
     *
     * @return stability gain (&gt; 0) if consumed, or 0 if none available
     */
    public static float consumeOneNutrient(Player player) {
        if (player == null) {
            return 0.0f;
        }
        Inventory inv = player.getInventory();
        int bestSlot = -1;
        float bestValue = 0.0f;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            float val = getNutrientStabilityValue(stack);
            if (val > bestValue) {
                bestValue = val;
                bestSlot = i;
            }
        }
        if (bestSlot >= 0 && bestValue > 0.0f) {
            ItemStack chosen = inv.getItem(bestSlot);
            ItemStack remainder = chosen.hasCraftingRemainingItem() ? chosen.getCraftingRemainingItem() : ItemStack.EMPTY;
            if (remainder.isEmpty()) {
                ResourceLocation rk = ForgeRegistries.ITEMS.getKey(chosen.getItem());
                if (rk != null && rk.getPath().endsWith("_bucket")) {
                    remainder = new ItemStack(Items.BUCKET);
                }
            }
            chosen.shrink(1);
            if (!remainder.isEmpty()) {
                inv.placeItemBackInInventory(remainder);
            }
            inv.setChanged();
            return bestValue;
        }
        return 0.0f;
    }
}
