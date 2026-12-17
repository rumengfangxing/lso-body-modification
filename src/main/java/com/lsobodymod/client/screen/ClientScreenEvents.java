package com.lsobodymod.client.screen;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.menu.ModMenus;
import com.lsobodymod.network.GuiActionPacket;
import com.lsobodymod.network.ModNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import sfiomn.legendarysurvivaloverhaul.client.screens.BodyHealthScreen;
import sfiomn.legendarysurvivaloverhaul.registry.KeyMappingRegistry;

import javax.annotation.Nullable;

/**
 * Client-side screen registration and LSO {@link BodyHealthScreen} takeover
 * with latency-safe open debouncing and expiring heal-context cleanup.
 */
public final class ClientScreenEvents {
    private static final long OPEN_DEBOUNCE_MS = 250L;
    private static final long HEAL_CONTEXT_TTL_MS = 2500L;

    private static PendingHealContext pendingHealContext;
    private static long pendingHealTimestampMs = 0L;
    private static long lastOpenRequestMs = 0L;

    private ClientScreenEvents() {
    }

    public static void clearClientState() {
        pendingHealContext = null;
        pendingHealTimestampMs = 0L;
        lastOpenRequestMs = 0L;
    }

    public static final class PendingHealContext {
        public final String itemRegistryName;
        public final InteractionHand hand;
        public int healingCharges;
        public final float healingValue;
        public final int healingTime;
        public final boolean consumeItem;
        public final boolean applyEffect;

        public PendingHealContext(String itemRegistryName,
                                  InteractionHand hand,
                                  int healingCharges,
                                  float healingValue,
                                  int healingTime,
                                  boolean consumeItem,
                                  boolean applyEffect) {
            this.itemRegistryName = itemRegistryName;
            this.hand = hand;
            this.healingCharges = healingCharges;
            this.healingValue = healingValue;
            this.healingTime = healingTime;
            this.consumeItem = consumeItem;
            this.applyEffect = applyEffect;
        }
    }

    @Nullable
    public static PendingHealContext consumePendingHealContext() {
        PendingHealContext ctx = pendingHealContext;
        pendingHealContext = null;
        if (ctx != null && Util.getMillis() - pendingHealTimestampMs > HEAL_CONTEXT_TTL_MS) {
            return null;
        }
        return ctx;
    }

    private static boolean canRequestOpenScreen() {
        return Util.getMillis() - lastOpenRequestMs >= OPEN_DEBOUNCE_MS;
    }

    private static boolean requestOpenScreen() {
        long now = Util.getMillis();
        if (now - lastOpenRequestMs < OPEN_DEBOUNCE_MS) {
            return false;
        }
        lastOpenRequestMs = now;
        ModNetwork.sendToServer(GuiActionPacket.openScreen());
        return true;
    }

    @Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() ->
                    MenuScreens.register(ModMenus.PLAYER_LIMBS_MENU.get(), PlayerLimbsScreen::new));
        }
    }

    @Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {
        }

        @SubscribeEvent
        public static void onScreenOpening(ScreenEvent.Opening event) {
            if (event.getNewScreen() instanceof BodyHealthScreen bhs) {
                // Check debounce BEFORE canceling BodyHealthScreen so rapid clicks never drop the screen or leave stale context
                if (!canRequestOpenScreen()) {
                    event.setCanceled(true);
                    return;
                }
                if (bhs instanceof BodyHealthScreenAccess access
                        && access.lsobodymod$getHealingCharges() > 0
                        && access.lsobodymod$getItemRegistryName() != null) {
                    pendingHealContext = new PendingHealContext(
                            access.lsobodymod$getItemRegistryName(),
                            access.lsobodymod$getHand(),
                            access.lsobodymod$getHealingCharges(),
                            access.lsobodymod$getHealingValue(),
                            access.lsobodymod$getHealingTime(),
                            access.lsobodymod$isConsumeItem(),
                            access.lsobodymod$isApplyEffect()
                    );
                    pendingHealTimestampMs = Util.getMillis();
                } else {
                    pendingHealContext = null;
                }
                if (requestOpenScreen()) {
                    event.setCanceled(true);
                } else {
                    pendingHealContext = null;
                }
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            if (pendingHealContext != null && Util.getMillis() - pendingHealTimestampMs > HEAL_CONTEXT_TTL_MS) {
                pendingHealContext = null;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            if (KeyMappingRegistry.showBodyHealth != null && KeyMappingRegistry.showBodyHealth.consumeClick()) {
                pendingHealContext = null;
                requestOpenScreen();
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            clearClientState();
        }
    }
}
