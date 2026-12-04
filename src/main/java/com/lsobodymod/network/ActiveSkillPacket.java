package com.lsobodymod.network;

import com.lsobodymod.logic.ActiveSkillHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S packet for body-modification keybind actions (buff toggle and active skill trigger).
 */
public class ActiveSkillPacket {
    public enum SkillKey {
        BUFF_TOGGLE,
        ACTIVE_TRIGGER
    }

    private final SkillKey key;

    public ActiveSkillPacket(SkillKey key) {
        this.key = key != null ? key : SkillKey.ACTIVE_TRIGGER;
    }

    public ActiveSkillPacket(FriendlyByteBuf buf) {
        this.key = buf.readEnum(SkillKey.class);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(key);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ServerPlayer player = ctx.getSender();
        if (player != null && player.isAlive() && !player.isSpectator()) {
            ActiveSkillHandler.handle(player, key);
        }
        ctx.setPacketHandled(true);
    }
}
