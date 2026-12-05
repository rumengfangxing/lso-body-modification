package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.compat.tacz.TaczCompat;
import com.lsobodymod.logic.ToolHandHandler;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.ToolHandCyclePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Client-only Forge event listener for {@code mech_tool_hand} recipe cycling,
 * main-hand swing suppression during block mining, and post-break grace tracking.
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

    @SubscribeEvent
    public static void onInteractionKeyTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null
                || TaczCompat.isHoldingGun(mc.player)
                || !ToolHandHandler.isToolHandActive(mc.player)) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult bhr) || mc.hitResult.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState state = mc.level.getBlockState(bhr.getBlockPos());
        if (state.isAir() || state.getDestroySpeed(mc.level, bhr.getBlockPos()) < 0.0f) {
            return;
        }
        event.setSwingHand(false);
        ToolHandClientHelper.recordBlockAttack(mc.player, state.is(BlockTags.LOGS));
        if (mc.gameMode != null && mc.gameMode.isDestroying() && mc.particleEngine != null) {
            mc.particleEngine.addBlockHitEffects(bhr.getBlockPos(), bhr);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ToolHandClientHelper.clientTick();
        }
    }

    @SubscribeEvent
    public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ToolHandClientHelper.reset();
    }
}
