package com.lsobodymod.network;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Central network channel and packet registration for {@link LSOBodyMod}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModNetwork {
    private static final String PROTOCOL_VERSION = "2";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(LSOBodyMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int nextPacketId = 0;

    private ModNetwork() {
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CHANNEL.messageBuilder(SyncBodyModificationPacket.class, nextPacketId++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(SyncBodyModificationPacket::encode)
                    .decoder(SyncBodyModificationPacket::new)
                    .consumerMainThread(SyncBodyModificationPacket::handle)
                    .add();

            CHANNEL.messageBuilder(GuiActionPacket.class, nextPacketId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(GuiActionPacket::encode)
                    .decoder(GuiActionPacket::new)
                    .consumerMainThread(GuiActionPacket::handle)
                    .add();

            CHANNEL.messageBuilder(ActiveSkillPacket.class, nextPacketId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(ActiveSkillPacket::encode)
                    .decoder(ActiveSkillPacket::new)
                    .consumerMainThread(ActiveSkillPacket::handle)
                    .add();

            CHANNEL.messageBuilder(ToolHandCyclePacket.class, nextPacketId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(ToolHandCyclePacket::encode)
                    .decoder(ToolHandCyclePacket::new)
                    .consumerMainThread(ToolHandCyclePacket::handle)
                    .add();

            CHANNEL.messageBuilder(SyncMechMaterialsPacket.class, nextPacketId++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(SyncMechMaterialsPacket::encode)
                    .decoder(SyncMechMaterialsPacket::new)
                    .consumerMainThread(SyncMechMaterialsPacket::handle)
                    .add();

            CHANNEL.messageBuilder(MovementContextPacket.class, nextPacketId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(MovementContextPacket::encode)
                    .decoder(MovementContextPacket::new)
                    .consumerMainThread(MovementContextPacket::handle)
                    .add();
        });
    }

    public static void sendToPlayer(ServerPlayer player, Object message) {
        if (player != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
        }
    }

    public static void sendToTrackingAndSelf(ServerPlayer player, Object message) {
        if (player != null) {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), message);
        }
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }
}
