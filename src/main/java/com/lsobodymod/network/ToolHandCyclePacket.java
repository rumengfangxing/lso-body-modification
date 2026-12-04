package com.lsobodymod.network;

import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.logic.ToolHandHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/**
 * C2S packet to cycle the active Create single-slot recipe index for {@code mech_tool_hand}.
 */
public class ToolHandCyclePacket {
    private final int delta;

    public ToolHandCyclePacket(int delta) {
        this.delta = delta >= 0 ? 1 : -1;
    }

    public ToolHandCyclePacket(FriendlyByteBuf buf) {
        this.delta = buf.readInt() >= 0 ? 1 : -1;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(this.delta);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && player.isAlive() && !player.isSpectator() && ToolHandHandler.isToolHandActive(player)) {
            ItemStack mainStack = player.getMainHandItem();
            List<CreateIntegrationBridge.SingleSlotMatch> matches =
                    CreateIntegrationBridge.findSingleSlotRecipes(mainStack, player.level());
            if (matches.size() >= 2) {
                BodyModificationProvider.get(player).ifPresent(cap -> {
                    int next = Math.floorMod(cap.getToolHandRecipeIndex() + this.delta, matches.size());
                    cap.setToolHandRecipeIndex(next);
                    cap.setToolHandAnimState(4);
                    cap.setToolHandAnimTicks(10);
                    cap.markDirty();
                    ModNetwork.sendToTrackingAndSelf(player, new SyncBodyModificationPacket(player.getId(), cap.serializeNBT()));
                    cap.setDirty(false);
                    CreateIntegrationBridge.SingleSlotMatch selected = matches.get(next);
                    player.displayClientMessage(
                            Component.translatable("message.lsobodymod.tool_hand.cycle",
                                    selected.typeName(), selected.previewResult().getHoverName()),
                            true
                    );
                });
            }
        }
        ctx.setPacketHandled(true);
    }
}
