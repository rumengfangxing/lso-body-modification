package com.lsobodymod.network;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.capability.BodyModificationProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side event handlers that synchronize {@link com.lsobodymod.api.IBodyModificationCapability} to clients.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BodyModSyncEvents {
    private BodyModSyncEvents() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            BodyModificationProvider.get(serverPlayer).ifPresent(cap -> {
                cap.setToolHandAnimTicks(0);
                cap.setToolHandAnimState(0);
            });
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer trackingPlayer
                && event.getTarget() instanceof Player targetPlayer) {
            BodyModificationProvider.get(targetPlayer).ifPresent(cap ->
                    ModNetwork.sendToPlayer(trackingPlayer,
                            new SyncBodyModificationPacket(targetPlayer.getId(), cap.serializeNBT()))
            );
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        BodyModificationProvider.get(serverPlayer).ifPresent(cap -> {
            int animTicks = cap.getToolHandAnimTicks();
            if (animTicks > 0) {
                int nextTicks = animTicks - 1;
                cap.setToolHandAnimTicks(nextTicks);
                if (nextTicks == 0 && cap.getToolHandAnimState() != 0) {
                    cap.setToolHandAnimState(0);
                }
            }
            if (cap.isDirty()) {
                ModNetwork.sendToTrackingAndSelf(serverPlayer,
                        new SyncBodyModificationPacket(serverPlayer.getId(), cap.serializeNBT()));
                cap.setDirty(false);
            }
        });
    }

    private static void syncToClient(ServerPlayer player) {
        BodyModificationProvider.get(player).ifPresent(cap -> {
            ModNetwork.sendToTrackingAndSelf(player,
                    new SyncBodyModificationPacket(player.getId(), cap.serializeNBT()));
            cap.setDirty(false);
        });
    }
}
