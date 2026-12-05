package com.lsobodymod.network;

import com.lsobodymod.logic.SprintBLimbOrganHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S packet for vanilla contextual movement triggers (mid-air double jump for
 * {@code pneumatic_leap_leg} and fluid jet dash for {@code fluid_turbine_foot})
 * without introducing any extra mod keybinds.
 */
public class MovementContextPacket {
    public enum Action {
        AIR_DOUBLE_JUMP,
        TURBINE_JET_DASH
    }

    private final Action action;

    public MovementContextPacket(Action action) {
        this.action = action;
    }

    public MovementContextPacket(FriendlyByteBuf buf) {
        this.action = buf.readEnum(Action.class);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(action);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && action != null) {
            SprintBLimbOrganHandler.handleMovementAction(player, action);
        }
        ctx.setPacketHandled(true);
    }
}
