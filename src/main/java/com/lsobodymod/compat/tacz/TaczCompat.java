package com.lsobodymod.compat.tacz;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Soft-compatibility helper for Timeless and Classics Zero (TACZ).
 * Uses zero compile-time or hard runtime dependencies on TACZ internals.
 */
public final class TaczCompat {
    public static final String TACZ_MODID = "tacz";
    private static final String IGUN_CLASS_NAME = "com.tacz.guns.api.item.IGun";

    private static volatile boolean iGunResolved = false;
    private static volatile Class<?> iGunClass = null;

    private TaczCompat() {
    }

    public static boolean isTaczLoaded() {
        return ModList.get().isLoaded(TACZ_MODID);
    }

    /**
     * Returns {@code true} if the entity is holding a TACZ firearm in either hand,
     * signaling that first-person prosthetic/organ overlays should yield to TACZ's gun viewmodel.
     */
    public static boolean isHoldingGun(LivingEntity entity) {
        if (entity == null || !isTaczLoaded()) {
            return false;
        }
        return isGunItem(entity.getMainHandItem()) || isGunItem(entity.getOffhandItem());
    }

    /**
     * Detects whether an {@link ItemStack} is a TACZ gun via {@code IGun} (soft reflection)
     * or fallback registry namespace/path check.
     */
    public static boolean isGunItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isTaczLoaded()) {
            return false;
        }
        Item item = stack.getItem();
        Class<?> gunInterface = resolveIGunClass();
        if (gunInterface != null) {
            return gunInterface.isInstance(item);
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return id != null && TACZ_MODID.equals(id.getNamespace()) && id.getPath().contains("gun");
    }

    private static Class<?> resolveIGunClass() {
        if (!iGunResolved) {
            synchronized (TaczCompat.class) {
                if (!iGunResolved) {
                    try {
                        iGunClass = Class.forName(IGUN_CLASS_NAME, false, TaczCompat.class.getClassLoader());
                    } catch (ClassNotFoundException | LinkageError ignored) {
                        iGunClass = null;
                    }
                    iGunResolved = true;
                }
            }
        }
        return iGunClass;
    }
}
