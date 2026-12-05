package com.lsobodymod.network;

import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.menu.PlayerLimbsMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * C2S packet for {@code PLAYER LIMBS} GUI actions: opening the server-backed menu,
 * toggling ★ star-marks, installing/stripping prosthetics/interfaces/organs, and quick care.
 */
public class GuiActionPacket {
    public enum Action {
        OPEN_SCREEN,
        TOGGLE_STAR_MARK,
        INSTALL_PROSTHETIC,
        INSTALL_INTERFACE,
        INSTALL_ORGAN,
        STRIP_LIMB,
        REMOVE_INTERFACE,
        REMOVE_ORGAN,
        CARE_BANDAGE,
        CARE_STABILIZE,
        CARE_WRENCH_REPAIR,
        CARE_RECHARGE,
        TOGGLE_AMPUTATED_OVERLAY,
        FEED_ORGAN_RESOURCE
    }

    private final Action action;
    @Nullable
    private final BodyPartEnum bodyPart;
    @Nullable
    private final ProstheticSlot prostheticSlot;
    @Nullable
    private final InterfaceSlot interfaceSlot;

    public GuiActionPacket(Action action,
                           @Nullable BodyPartEnum bodyPart,
                           @Nullable ProstheticSlot prostheticSlot,
                           @Nullable InterfaceSlot interfaceSlot) {
        this.action = action;
        this.bodyPart = bodyPart;
        this.prostheticSlot = prostheticSlot;
        this.interfaceSlot = interfaceSlot;
    }

    public static GuiActionPacket openScreen() {
        return new GuiActionPacket(Action.OPEN_SCREEN, null, null, null);
    }

    public static GuiActionPacket toggleStarMark(BodyPartEnum part) {
        return new GuiActionPacket(Action.TOGGLE_STAR_MARK, part, null, null);
    }

    public static GuiActionPacket toggleAmputatedOverlay() {
        return new GuiActionPacket(Action.TOGGLE_AMPUTATED_OVERLAY, null, null, null);
    }

    public static GuiActionPacket ofLimb(Action action, ProstheticSlot slot) {
        return new GuiActionPacket(action, slot != null ? slot.getBodyPart() : null, slot, null);
    }

    public static GuiActionPacket ofInterface(Action action, InterfaceSlot slot) {
        return new GuiActionPacket(action, slot != null ? slot.getBodyPart() : null, null, slot);
    }

    public static GuiActionPacket care(Action action,
                                       @Nullable BodyPartEnum part,
                                       @Nullable ProstheticSlot prostheticSlot,
                                       @Nullable InterfaceSlot interfaceSlot) {
        return new GuiActionPacket(action, part, prostheticSlot, interfaceSlot);
    }

    public GuiActionPacket(FriendlyByteBuf buf) {
        this.action = buf.readEnum(Action.class);
        this.bodyPart = buf.readBoolean() ? buf.readEnum(BodyPartEnum.class) : null;
        this.prostheticSlot = buf.readBoolean() ? buf.readEnum(ProstheticSlot.class) : null;
        this.interfaceSlot = buf.readBoolean() ? buf.readEnum(InterfaceSlot.class) : null;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeBoolean(bodyPart != null);
        if (bodyPart != null) {
            buf.writeEnum(bodyPart);
        }
        buf.writeBoolean(prostheticSlot != null);
        if (prostheticSlot != null) {
            buf.writeEnum(prostheticSlot);
        }
        buf.writeBoolean(interfaceSlot != null);
        if (interfaceSlot != null) {
            buf.writeEnum(interfaceSlot);
        }
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && action != null) {
            if (action == Action.OPEN_SCREEN) {
                if (player.isAlive() && !player.isSpectator()) {
                    BodyModificationProvider.get(player).ifPresent(cap ->
                            ModNetwork.sendToPlayer(player, new SyncBodyModificationPacket(player.getId(), cap.serializeNBT())));
                    NetworkHooks.openScreen(player, new SimpleMenuProvider(
                            (containerId, inv, p) -> new PlayerLimbsMenu(containerId, inv),
                            Component.translatable("screen.lsobodymod.player_limbs")
                    ));
                }
            } else if (player.containerMenu instanceof PlayerLimbsMenu menu) {
                if (action == Action.TOGGLE_AMPUTATED_OVERLAY) {
                    BodyModificationProvider.get(player).ifPresent(cap -> {
                        cap.setShowAmputatedOverlay(!cap.isShowAmputatedOverlay());
                        PlayerLimbsMenu.syncCapability(player, cap);
                    });
                } else if (action == Action.TOGGLE_STAR_MARK && bodyPart != null) {
                    BodyModificationProvider.get(player).ifPresent(cap -> {
                        long gameTime = player.level().getGameTime();
                        if (cap.isInCombatLock(gameTime)) {
                            long ticksLeft = cap.getCombatLockUntilGameTime() - gameTime;
                            int seconds = Math.max(1, (int) Math.ceil(ticksLeft / 20.0));
                            player.displayClientMessage(Component.translatable("message.lsobodymod.combat_locked", seconds), true);
                            return;
                        }
                        boolean next = !cap.isStarMarked(bodyPart);
                        if (cap.setStarMarked(bodyPart, next)) {
                            ModNetwork.sendToTrackingAndSelf(player, new SyncBodyModificationPacket(player.getId(), cap.serializeNBT()));
                            cap.setDirty(false);
                        } else {
                            player.displayClientMessage(Component.translatable("message.lsobodymod.star_mark_limit", cap.getMaxStarMarks()), true);
                        }
                    });
                } else {
                    switch (action) {
                        case INSTALL_PROSTHETIC -> menu.handleInstallProsthetic(player, prostheticSlot);
                        case INSTALL_INTERFACE -> menu.handleInstallInterface(player, interfaceSlot);
                        case INSTALL_ORGAN -> menu.handleInstallOrgan(player, interfaceSlot);
                        case STRIP_LIMB -> menu.handleStripLimb(player, prostheticSlot);
                        case REMOVE_INTERFACE -> menu.handleRemoveInterface(player, interfaceSlot);
                        case REMOVE_ORGAN -> menu.handleRemoveOrgan(player, interfaceSlot);
                        case CARE_BANDAGE -> menu.handleCareBandage(player, bodyPart);
                        case CARE_STABILIZE -> menu.handleCareStabilize(player, prostheticSlot, interfaceSlot);
                        case CARE_WRENCH_REPAIR -> menu.handleCareWrenchRepair(player, prostheticSlot);
                        case CARE_RECHARGE -> menu.handleCareRecharge(player, prostheticSlot, interfaceSlot);
                        case FEED_ORGAN_RESOURCE -> menu.handleFeedOrganResource(player, interfaceSlot);
                        default -> {
                        }
                    }
                }
            }
        }
        ctx.setPacketHandled(true);
    }
}
