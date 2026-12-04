package com.lsobodymod.mixin;

import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.logic.HandLockHandler;
import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Protects the locked offhand slot from creative-mode slot packets and preserves the player's
 * preferred main arm across client-options updates when a right-hand alien prosthetic forces LEFT.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerHandMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(
            method = "handleSetCreativeModeSlot",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void lsobodymod$onHandleSetCreativeModeSlot(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        if (this.player == null || !this.player.gameMode.isCreative()) {
            return;
        }
        int slotNum = packet.getSlotNum();
        boolean touchesLockedOffhand = slotNum == 45
                && (HandLockHandler.hasAlienHand(this.player) || HandLockHandler.isOffhandAmputated(this.player));
        boolean carriesBound = BoundAlienHandItem.isBoundAlienHand(packet.getItem());
        if (touchesLockedOffhand || carriesBound) {
            ci.cancel();
            this.player.inventoryMenu.broadcastFullState();
        }
    }

    @Inject(
            method = "handleClientInformation",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;updateOptions(Lnet/minecraft/network/protocol/game/ServerboundClientInformationPacket;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void lsobodymod$onHandleClientInformation(ServerboundClientInformationPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        HumanoidArm clientArm = packet.mainHand();
        BodyModificationProvider.get(this.player).ifPresent(cap -> {
            if (cap.getSavedMainArm() != clientArm) {
                cap.setSavedMainArm(clientArm);
                cap.markDirty();
            }
        });
        if (HandLockHandler.shouldForceLeftMainArm(this.player) && this.player.getMainArm() != HumanoidArm.LEFT) {
            this.player.setMainArm(HumanoidArm.LEFT);
        }
    }
}
