package com.lsobodymod.compat.goety;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Zero-hard-dependency reflection bridge for Goety Soul Energy integration.
 * Strictly invokes {@code SEHelper.decreaseSoulsNoDiscount(Player, int)} to bypass
 * wizard-robe {@code soulDiscount} reductions and prevent infinite Soul-to-FE loops.
 */
public final class GoetySoulBridge {
    public static final String GOETY_MODID = "goety";

    private static volatile boolean resolved = false;
    private static volatile Method getSoulsContainerMethod;
    private static volatile Method getSoulAmountIntMethod;
    private static volatile Method decreaseSoulsNoDiscountMethod;
    private static volatile boolean warned = false;

    private GoetySoulBridge() {
    }

    public static boolean isGoetyLoaded() {
        return ModList.get().isLoaded(GOETY_MODID);
    }

    /**
     * Returns the player's available Goety Soul Energy if they have a valid soul container
     * (Totem / Arca), or 0 when Goety is absent or no container is active.
     */
    public static int getAvailableSouls(Player player) {
        if (player == null || !isGoetyLoaded()) {
            return 0;
        }
        resolveMethods();
        if (getSoulsContainerMethod == null || getSoulAmountIntMethod == null) {
            return 0;
        }
        try {
            Object hasContainer = getSoulsContainerMethod.invoke(null, player);
            if (!(hasContainer instanceof Boolean b) || !b) {
                return 0;
            }
            Object raw = getSoulAmountIntMethod.invoke(null, player);
            return raw instanceof Number n ? Math.max(0, n.intValue()) : 0;
        } catch (Throwable t) {
            warnOnce("Failed to read Goety Soul Energy via SEHelper", t);
            return 0;
        }
    }

    /**
     * Consumes up to {@code maxSouls} Goety Soul Energy without robe discounts
     * via {@code SEHelper.decreaseSoulsNoDiscount(player, amount)}.
     *
     * @return actual souls consumed (&ge; 0)
     */
    public static int consumeSoulsNoDiscount(Player player, int maxSouls) {
        if (player == null || maxSouls <= 0 || !isGoetyLoaded()) {
            return 0;
        }
        resolveMethods();
        if (decreaseSoulsNoDiscountMethod == null) {
            return 0;
        }
        int available = getAvailableSouls(player);
        int toConsume = Math.min(available, maxSouls);
        if (toConsume <= 0) {
            return 0;
        }
        try {
            decreaseSoulsNoDiscountMethod.invoke(null, player, toConsume);
            return toConsume;
        } catch (Throwable t) {
            warnOnce("Failed to deduct Goety Soul Energy via SEHelper.decreaseSoulsNoDiscount", t);
            return 0;
        }
    }

    private static void resolveMethods() {
        if (resolved) {
            return;
        }
        synchronized (GoetySoulBridge.class) {
            if (resolved) {
                return;
            }
            try {
                Class<?> seHelper = Class.forName(
                        "com.Polarice3.Goety.utils.SEHelper",
                        false,
                        GoetySoulBridge.class.getClassLoader()
                );
                getSoulsContainerMethod = seHelper.getMethod("getSoulsContainer", Player.class);
                getSoulAmountIntMethod = seHelper.getMethod("getSoulAmountInt", Player.class);
                decreaseSoulsNoDiscountMethod = seHelper.getMethod("decreaseSoulsNoDiscount", Player.class, int.class);
            } catch (Throwable t) {
                getSoulsContainerMethod = null;
                getSoulAmountIntMethod = null;
                decreaseSoulsNoDiscountMethod = null;
                warnOnce("Could not resolve Goety SEHelper reflection hooks", t);
            }
            resolved = true;
        }
    }

    private static void warnOnce(String message, Throwable t) {
        if (!warned) {
            warned = true;
            LSOBodyMod.LOGGER.warn("[GoetySoulBridge] {}: {}", message, t.getMessage());
        }
    }
}
