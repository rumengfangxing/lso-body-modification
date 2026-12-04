package com.lsobodymod.network;

import com.lsobodymod.capability.BodyModificationProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * S2C packet syncing the full {@link com.lsobodymod.api.IBodyModificationCapability} NBT state to a client player entity.
 */
public class SyncBodyModificationPacket {
    private final int entityId;
    private final CompoundTag data;

    public SyncBodyModificationPacket(int entityId, CompoundTag data) {
        this.entityId = entityId;
        this.data = data != null ? data.copy() : new CompoundTag();
    }

    public SyncBodyModificationPacket(CompoundTag data) {
        this(-1, data);
    }

    public SyncBodyModificationPacket(FriendlyByteBuf buf) {
        this.entityId = buf.readVarInt();
        CompoundTag read = buf.readNbt();
        this.data = read != null ? read : new CompoundTag();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeNbt(data);
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.handle(this));
        ctx.setPacketHandled(true);
    }

    private static final class ClientHandler {
        private static void handle(SyncBodyModificationPacket msg) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Player target = msg.entityId >= 0
                    ? (mc.level.getEntity(msg.entityId) instanceof Player p ? p : null)
                    : mc.player;
            if (target == null) {
                return;
            }
            BodyModificationProvider.get(target).ifPresent(cap -> {
                cap.deserializeNBT(msg.data);
                cap.setDirty(false);
            });
        }
    }
}
