package com.lsobodymod.network;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side event handlers that synchronize {@link com.lsobodymod.api.IBodyModificationCapability} to clients,
 * tick relative cooldowns (dimension-safe), and dispatch API {@link IBodyPartBehavior#onServerSecondTick} hooks.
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
            // Clear stale combat lock on dimension change so cross-dimension transitions never jam GUI stripping.
            BodyModificationProvider.get(serverPlayer).ifPresent(cap -> {
                if (cap.getCombatLockTicks() > 0) {
                    cap.setCombatLockTicks(0);
                }
            });
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            BodyModificationProvider.get(serverPlayer).ifPresent(cap -> cap.setCombatLockTicks(0));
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
            cap.decrementCooldownTicksSilent();
            int animTicks = cap.getToolHandAnimTicks();
            if (animTicks > 0) {
                cap.decrementToolHandAnimTicksSilent();
                if (cap.getToolHandAnimTicks() == 0 && cap.getToolHandAnimState() != 0) {
                    cap.setToolHandAnimState(0);
                }
            }

            // Dispatch third-party / API behavior second-ticks cleanly
            if (serverPlayer.isAlive() && serverPlayer.tickCount % 20 == 0) {
                for (ProstheticSlot slot : ProstheticSlot.values()) {
                    LimbState limb = cap.getLimbState(slot);
                    if (!limb.isAmputated()) {
                        ItemStack stack = limb.getProstheticStack();
                        IBodyPartBehavior behavior = BodyModApi.getPartBehavior(stack);
                        if (behavior != null) {
                            behavior.onServerSecondTick(serverPlayer, cap, slot, null, stack);
                        }
                    }
                }
                for (InterfaceSlot slot : InterfaceSlot.values()) {
                    OrganMountState mount = cap.getOrganMount(slot);
                    if (mount.hasOrgan() && mount.isActive()) {
                        ItemStack stack = mount.getOrganStack();
                        IBodyPartBehavior behavior = BodyModApi.getPartBehavior(stack);
                        if (behavior != null) {
                            behavior.onServerSecondTick(serverPlayer, cap, null, slot, stack);
                        }
                    }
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
