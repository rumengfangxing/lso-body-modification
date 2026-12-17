package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Lightweight, unobtrusive in-game HUD telemetry overlay for installed prosthetics and organs.
 * Only renders when the player has at least one non-native modification or amputation.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BodyModHudOverlay {
    private BodyModHudOverlay() {
    }

    @SubscribeEvent
    public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("bodymod_telemetry", BodyModHudOverlay::render);
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) {
            return;
        }
        LocalPlayer player = mc.player;
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean hasAnyMod = false;
        boolean hasMech = false;
        boolean hasBio = false;
        float minBioStability = 100.0f;

        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState state = cap.getLimbState(slot);
            if (state.isAmputated()) {
                hasAnyMod = true;
            } else if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
                hasAnyMod = true;
                hasMech = true;
            } else if (state.getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
                hasAnyMod = true;
                hasBio = true;
                minBioStability = Math.min(minBioStability, state.getStability());
            }
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasInterface() || mount.hasOrgan()) {
                hasAnyMod = true;
                if (mount.hasOrgan()) {
                    var organStack = mount.getOrganStack();
                    var track = BodyModApi.resolveTrackForStack(organStack, null);
                    if (organStack.is(ModTags.Items.ORGANS_MECH) || (track != null && track.requiresWrenchToStrip())) {
                        hasMech = true;
                    }
                    if (organStack.is(ModTags.Items.ORGANS_BIO) || (track != null && !track.requiresWrenchToStrip() && !BodyModApi.TRACK_NATIVE.equals(track.getId()))) {
                        hasBio = true;
                        minBioStability = Math.min(minBioStability, mount.getLocalStability());
                    }
                }
            }
        }

        if (!hasAnyMod) {
            return;
        }

        // Subtle Tactical Visor HUD corner brackets when tactical_scanner_visor is mounted in EYE
        OrganMountState eyeMount = cap.getOrganMount(InterfaceSlot.EYE);
        if (eyeMount.hasOrgan() && eyeMount.isActive()
                && eyeMount.getOrganStack().is(ModItems.TACTICAL_SCANNER_VISOR.get())) {
            renderVisorBrackets(g, screenWidth, screenHeight);
        }

        Font font = mc.font;
        int width = 114;

        boolean hasFine = BodyModApi.hasFineManipulation(player, cap);
        boolean hasAux = BodyModApi.hasAuxiliaryFineManipulation(player, cap);
        int cdTicks = cap.getActiveSkillCooldownTicks();
        int fe = cap.getFeBuffer();
        int maxFe = cap.getMaxFeBuffer();
        float air = cap.getAirBuffer();
        float maxAir = cap.getMaxAirBuffer();
        boolean showFe = hasMech && maxFe > 0;
        boolean showAir = hasMech && maxAir > 0.0f;

        int rows = 1; // status header row
        if (showFe) {
            rows++;
        }
        if (showAir) {
            rows++;
        }
        if (hasBio) {
            rows++;
        }
        if (cdTicks > 0) {
            rows++;
        }

        int height = 6 + rows * 11;
        int hotbarRight = screenWidth / 2 + 96;
        int x;
        int y;
        if (hotbarRight + width + 6 <= screenWidth) {
            x = hotbarRight;
            y = Math.max(6, screenHeight - height - 6);
        } else {
            // Narrow screen (e.g. 720p Scale 3): dock cleanly above hotbar right edge instead of covering slots 7-9
            x = Math.max(6, screenWidth - width - 6);
            y = Math.max(6, screenHeight - height - 30);
        }
        int borderColor = hasMech && !hasBio ? 0xCC4CC9F0 : (hasBio && !hasMech ? 0xCCD94A5A : 0xCCD49A3A);
        g.fill(x, y, x + width, y + height, 0xA8141820);
        g.renderOutline(x, y, width, height, borderColor);

        int cy = y + 4;
        // Row 1: Fine manipulation badge + Buff state
        String fineLabel;
        int fineColor;
        if (!hasFine) {
            fineLabel = Component.translatableWithFallback("hud.lsobodymod.no_fine", "NO FINE").getString();
            fineColor = 0xFFFF6B6B;
        } else if (hasAux) {
            fineLabel = Component.translatableWithFallback("hud.lsobodymod.aux_fine", "AUX OK").getString();
            fineColor = 0xFF4CC9F0;
        } else {
            fineLabel = Component.translatableWithFallback("hud.lsobodymod.fine_ok", "FINE OK").getString();
            fineColor = 0xFF80ED99;
        }
        g.drawString(font, fineLabel, x + 5, cy, fineColor, false);

        String buffTag = cap.isBuffToggleActive() ? "BUF:ON" : "BUF:OFF";
        int buffColor = cap.isBuffToggleActive() ? 0xFFE9C46A : 0xFF7B8794;
        g.drawString(font, buffTag, x + width - font.width(buffTag) - 5, cy, buffColor, false);
        cy += 11;

        // Row 2: Mech FE bar
        if (showFe) {
            float ratio = Math.min(1.0f, Math.max(0.0f, (float) fe / Math.max(1, maxFe)));
            String label = fe >= 1000 ? ("FE " + (fe / 1000) + "k") : ("FE " + fe);
            drawCompactBar(g, font, x + 5, cy, width - 10, ratio, 0xFF4CC9F0, label);
            cy += 11;
        }

        // Row 2b: Mech Air bar (shown independently of FE bar)
        if (showAir) {
            float ratio = Math.min(1.0f, Math.max(0.0f, air / Math.max(1.0f, maxAir)));
            drawCompactBar(g, font, x + 5, cy, width - 10, ratio, 0xFFF4A261, "AIR " + Math.round(air));
            cy += 11;
        }

        // Row 3: Bio Stability bar
        if (hasBio) {
            float ratio = Math.min(1.0f, Math.max(0.0f, minBioStability / 100.0f));
            int barColor = minBioStability < 30.0f ? 0xFFE63946 : (minBioStability < 65.0f ? 0xFFF4A261 : 0xFFB5E48C);
            drawCompactBar(g, font, x + 5, cy, width - 10, ratio, barColor, "BIO " + Math.round(minBioStability) + "%");
            cy += 11;
        }

        // Row 4: Active skill cooldown
        if (cdTicks > 0) {
            int secs = Math.max(1, (cdTicks + 19) / 20);
            String cdText = Component.translatableWithFallback("hud.lsobodymod.skill_cd", "CD: %ds", secs).getString();
            g.drawString(font, cdText, x + 5, cy, 0xFFFFB703, false);
        }
    }

    private static void drawCompactBar(GuiGraphics g, Font font, int x, int y, int width,
                                       float ratio, int fillColor, String label) {
        int barW = Math.max(24, width - 48);
        g.drawString(font, label, x, y, 0xFFD8DEE9, false);
        int bx = x + width - barW;
        int by = y + 2;
        g.fill(bx, by, bx + barW, by + 5, 0xFF232A36);
        int fillW = Math.round(barW * ratio);
        if (fillW > 0) {
            g.fill(bx, by, bx + fillW, by + 5, fillColor);
        }
    }

    private static void renderVisorBrackets(GuiGraphics g, int w, int h) {
        int c = 0x554CC9F0;
        int m = 12;
        int len = 16;
        // Top-left
        g.fill(m, m, m + len, m + 1, c);
        g.fill(m, m, m + 1, m + len, c);
        // Top-right
        g.fill(w - m - len, m, w - m, m + 1, c);
        g.fill(w - m - 1, m, w - m, m + len, c);
        // Bottom-left
        g.fill(m, h - m - 1, m + len, h - m, c);
        g.fill(m, h - m - len, m + 1, h - m, c);
        // Bottom-right
        g.fill(w - m - len, h - m - 1, w - m, h - m, c);
        g.fill(w - m - 1, h - m - len, w - m, h - m, c);
    }
}
