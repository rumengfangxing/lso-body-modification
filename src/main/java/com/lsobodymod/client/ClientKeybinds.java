package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.network.ActiveSkillPacket;
import com.lsobodymod.network.ModNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Client-side keybindings for body modification buff toggles and active skills.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientKeybinds {
    public static final String CATEGORY = "key.categories.lsobodymod";

    public static final KeyMapping BUFF_TOGGLE = new KeyMapping(
            "key.lsobodymod.buff_toggle",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            CATEGORY
    );

    public static final KeyMapping ACTIVE_TRIGGER = new KeyMapping(
            "key.lsobodymod.active_trigger",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY
    );

    private ClientKeybinds() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(BUFF_TOGGLE);
        event.register(ACTIVE_TRIGGER);
    }

    @Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeEvents {
        private ForgeEvents() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) {
                return;
            }
            while (BUFF_TOGGLE.consumeClick()) {
                ModNetwork.sendToServer(new ActiveSkillPacket(ActiveSkillPacket.SkillKey.BUFF_TOGGLE));
            }
            while (ACTIVE_TRIGGER.consumeClick()) {
                ModNetwork.sendToServer(new ActiveSkillPacket(ActiveSkillPacket.SkillKey.ACTIVE_TRIGGER));
            }
        }
    }
}
