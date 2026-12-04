package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.logic.ToolHandHandler;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.ToolHandCyclePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Client-only Forge event listener for {@code mech_tool_hand} recipe cycling.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ToolHandClientEvents {
    private ToolHandClientEvents() {
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || !mc.player.isShiftKeyDown()) {
            return;
        }
        if (!ToolHandHandler.isToolHandActive(mc.player)) {
            return;
        }
        ItemStack mainStack = mc.player.getMainHandItem();
        if (mainStack.isEmpty()) {
            return;
        }
        List<CreateIntegrationBridge.SingleSlotMatch> matches =
                CreateIntegrationBridge.findSingleSlotRecipes(mainStack, mc.player.level());
        if (matches.size() < 2) {
            return;
        }
        int delta = event.getScrollDelta() > 0 ? -1 : 1;
        ModNetwork.sendToServer(new ToolHandCyclePacket(delta));
        event.setCanceled(true);
    }
}
