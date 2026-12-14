package com.lsobodymod.compat.goety;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Zero-hard-dependency reflection bridge for Goety Soul Energy integration.
 * Strictly checks the boolean return value of {@code SEHelper.decreaseSoulsNoDiscount(Player, int)}
 * to prevent free FE/skill exploits when deduction fails.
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
            Object result = decreaseSoulsNoDiscountMethod.invoke(null, player, toConsume);
            if (result instanceof Boolean ok && !ok) {
                return 0;
            }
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
            Class<?> seHelper = null;
            try {
                seHelper = Class.forName(
                        "com.Polarice3.Goety.utils.SEHelper",
                        false,
                        GoetySoulBridge.class.getClassLoader()
                );
            } catch (Throwable t) {
                warnOnce("Could not locate Goety SEHelper class", t);
            }
            if (seHelper != null) {
                try {
                    getSoulsContainerMethod = seHelper.getMethod("getSoulsContainer", Player.class);
                } catch (Throwable t) {
                    warnOnce("Could not resolve SEHelper#getSoulsContainer", t);
                }
                try {
                    getSoulAmountIntMethod = seHelper.getMethod("getSoulAmountInt", Player.class);
                } catch (Throwable t) {
                    warnOnce("Could not resolve SEHelper#getSoulAmountInt", t);
                }
                try {
                    decreaseSoulsNoDiscountMethod = seHelper.getMethod("decreaseSoulsNoDiscount", Player.class, int.class);
                } catch (Throwable t) {
                    warnOnce("Could not resolve SEHelper#decreaseSoulsNoDiscount", t);
                }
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
