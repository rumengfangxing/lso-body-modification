package com.lsobodymod.client.screen;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyTrackDefinition;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.CopperFluidSacItem;
import com.lsobodymod.item.ElectricCoreItem;
import com.lsobodymod.item.FurnaceCoreItem;
import com.lsobodymod.item.PneumaticCoreItem;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.SlotCompatibilityValidator;
import net.minecraftforge.fluids.FluidStack;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.network.GuiActionPacket;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.IBodyDamageCapability;
import sfiomn.legendarysurvivaloverhaul.network.packets.BodyPartHealingTimeMessage;
import sfiomn.legendarysurvivaloverhaul.util.CapabilityUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Left-shifted dual-column {@code PLAYER LIMBS} screen ({@code 348×220}):
 * <ul>
 *     <li>Left overview ({@code 150px}): placeholder anatomical figure, ★ star-mark borders,
 *     dual-track bars, malfunction badges, and rich hover tooltips.</li>
 *     <li>Right operation panel ({@code 198px}): slot chain ({@code [义肢槽] → [接口槽] → [器官槽] → [独立能源/状态]}),
 *     hold-to-strip button, quick care &amp; ★ toggle buttons, combat-lock indicator, and {@code 9×4} inventory.</li>
 * </ul>
 */
public class PlayerLimbsScreen extends AbstractContainerScreen<PlayerLimbsMenu> {
    private static final long STRIP_HOLD_DURATION_MS = 1500L;

    // Reserved GUI atlas textures matching docs/art_outsourcing/01_gui_player_limbs.md
    private static final ResourceLocation TEX_PLAYER_LIMBS_BG =
            new ResourceLocation(LSOBodyMod.MODID, "textures/gui/player_limbs_bg.png");
    private static final ResourceLocation TEX_ANATOMICAL_LAYERS =
            new ResourceLocation(LSOBodyMod.MODID, "textures/gui/anatomical_figure_layers.png");
    private static final ResourceLocation TEX_STAR_MARK_FRAME =
            new ResourceLocation(LSOBodyMod.MODID, "textures/gui/star_mark_frame.png");
    private static final ResourceLocation TEX_DUAL_TRACK_BARS =
            new ResourceLocation(LSOBodyMod.MODID, "textures/gui/dual_track_bars.png");
    private static final ResourceLocation TEX_GUI_WIDGETS =
            new ResourceLocation(LSOBodyMod.MODID, "textures/gui/gui_widgets.png");

    private record LimbRegion(
            String id,
            String label,
            BodyPartEnum bodyPart,
            @Nullable ProstheticSlot prostheticSlot,
            int drawX, int drawY, int drawW, int drawH,
            int u, int dy,
            int x, int y, int w, int h,
            int barX, int barY, int barW
    ) {
        boolean contains(int relX, int relY) {
            return relX >= x && relX < x + w && relY >= y && relY < y + h;
        }
    }

    private record TabBounds(InterfaceSlot slot, int x, int y, int w, int h) {
        boolean contains(int relX, int relY) {
            return relX >= x && relX < x + w && relY >= y && relY < y + h;
        }
    }

    private final List<LimbRegion> limbRegions = new ArrayList<>();
    private final Map<BodyPartEnum, Float> prevHealthMap = new EnumMap<>(BodyPartEnum.class);
    private final Map<BodyPartEnum, Integer> flashCounters = new EnumMap<>(BodyPartEnum.class);
    @Nullable
    private ClientScreenEvents.PendingHealContext healContext;

    private LimbRegion selectedRegion;
    private InterfaceSlot selectedInterfaceSlot = InterfaceSlot.CHEST;

    private boolean holdingStrip = false;
    private long stripHoldStartMs = 0L;
    private boolean show3dPreview = false;

    public PlayerLimbsScreen(PlayerLimbsMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = PlayerLimbsMenu.GUI_WIDTH;
        this.imageHeight = PlayerLimbsMenu.GUI_HEIGHT;
        this.healContext = ClientScreenEvents.consumePendingHealContext();
        initRegions();
        this.selectedRegion = limbRegions.get(1); // Default to CHEST
        this.selectedInterfaceSlot = InterfaceSlot.CHEST;
    }

    private void initRegions() {
        limbRegions.clear();
        limbRegions.add(new LimbRegion("head", "HEAD", BodyPartEnum.HEAD, null,
                61, 63, 28, 26, 0, 0, 61, 63, 28, 26, 60, 52, 30));
        limbRegions.add(new LimbRegion("chest", "CHEST", BodyPartEnum.CHEST, null,
                61, 89, 28, 34, 28, 0, 61, 89, 28, 34, 60, 102, 30));
        limbRegions.add(new LimbRegion("right_arm", "R.A", BodyPartEnum.RIGHT_ARM, ProstheticSlot.RIGHT_ARM,
                23, 89, 38, 34, 56, 0, 40, 89, 21, 20, 16, 80, 30));
        limbRegions.add(new LimbRegion("left_arm", "L.A", BodyPartEnum.LEFT_ARM, ProstheticSlot.LEFT_ARM,
                89, 89, 38, 34, 94, 0, 89, 89, 21, 20, 104, 80, 30));
        limbRegions.add(new LimbRegion("right_hand", "R.H", BodyPartEnum.RIGHT_ARM, ProstheticSlot.RIGHT_HAND,
                23, 89, 38, 34, 132, 0, 21, 103, 21, 20, 16, 126, 24));
        limbRegions.add(new LimbRegion("left_hand", "L.H", BodyPartEnum.LEFT_ARM, ProstheticSlot.LEFT_HAND,
                89, 89, 38, 34, 170, 0, 108, 103, 21, 20, 110, 126, 24));
        limbRegions.add(new LimbRegion("right_leg", "R.L", BodyPartEnum.RIGHT_LEG, ProstheticSlot.RIGHT_LEG,
                60, 123, 16, 36, 208, 0, 60, 123, 16, 36, 24, 138, 30));
        limbRegions.add(new LimbRegion("left_leg", "L.L", BodyPartEnum.LEFT_LEG, ProstheticSlot.LEFT_LEG,
                75, 123, 16, 36, 224, 0, 75, 123, 16, 36, 96, 138, 30));
        limbRegions.add(new LimbRegion("right_foot", "R.F", BodyPartEnum.RIGHT_FOOT, ProstheticSlot.RIGHT_FOOT,
                60, 159, 14, 10, 240, 0, 60, 159, 14, 10, 24, 161, 30));
        limbRegions.add(new LimbRegion("left_foot", "L.F", BodyPartEnum.LEFT_FOOT, ProstheticSlot.LEFT_FOOT,
                76, 159, 14, 10, 240, 12, 76, 159, 14, 10, 96, 161, 30));
    }

    @Override
    protected void init() {
        super.init();
        if (this.width >= 440) {
            this.leftPos = Math.max(8, (this.width - this.imageWidth) / 2 - 48);
        }
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 9999;
        this.inventoryLabelY = 9999;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // Update 4-tick hit/heal flash timers
        for (BodyPartEnum part : BodyPartEnum.values()) {
            int rem = flashCounters.getOrDefault(part, 0);
            if (rem > 0) {
                flashCounters.put(part, rem - 1);
            }
        }
        IBodyDamageCapability lsoCap = getLsoCap();
        if (lsoCap != null) {
            for (BodyPartEnum part : BodyPartEnum.values()) {
                float curHp = Math.max(0.0f, lsoCap.getBodyPartMaxHealth(part) - lsoCap.getBodyPartDamage(part));
                Float prev = prevHealthMap.put(part, curHp);
                if (prev != null && Math.abs(curHp - prev) > 0.05f) {
                    flashCounters.put(part, 4);
                }
            }
        }

        if (!holdingStrip) {
            return;
        }
        if (minecraft == null || !minecraft.isWindowActive()) {
            holdingStrip = false;
            return;
        }
        int winW = Math.max(1, minecraft.getWindow().getScreenWidth());
        int winH = Math.max(1, minecraft.getWindow().getScreenHeight());
        int relX = (int) (minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / (double) winW) - this.leftPos;
        int relY = (int) (minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / (double) winH) - this.topPos;
        if (relX < 158 || relX >= 340 || relY < 80 || relY >= 98) {
            holdingStrip = false;
            return;
        }
        IBodyModificationCapability cap = getCap();
        LimbState limbState = (cap != null && selectedRegion.prostheticSlot != null)
                ? cap.getLimbState(selectedRegion.prostheticSlot) : null;
        long gameTime = minecraft.level != null ? minecraft.level.getGameTime() : 0L;
        boolean combatLocked = cap != null && cap.isInCombatLock(gameTime);
        boolean canStrip = selectedRegion.prostheticSlot != null
                && limbState != null
                && !limbState.isAmputated()
                && !combatLocked
                && SlotCompatibilityValidator.canStripProsthetic(cap, selectedRegion.prostheticSlot);
        if (!canStrip) {
            holdingStrip = false;
            return;
        }
        if (Util.getMillis() - stripHoldStartMs >= STRIP_HOLD_DURATION_MS) {
            holdingStrip = false;
            ModNetwork.sendToServer(GuiActionPacket.ofLimb(GuiActionPacket.Action.STRIP_LIMB, selectedRegion.prostheticSlot));
        }
    }

    @Override
    public void removed() {
        this.holdingStrip = false;
        super.removed();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        float leftTitleMaxW = 104.0f;
        if (healContext != null && healContext.healingCharges > 0) {
            Component healComp = Component.translatable("gui.lsobodymod.heal_charges", healContext.healingCharges);
            float healW = Math.min(44.0f, (float) this.font.width(healComp));
            drawFittedText(guiGraphics, healComp, 111.0f - healW, 4.0f, healW, 12.0f, 0.65f, 1.0f, 0xFF228822);
            leftTitleMaxW = Math.max(40.0f, 111.0f - healW - 10.0f);
        }
        drawFittedText(guiGraphics, Component.translatable("gui.lsobodymod.title"),
                8.0f, 4.0f, leftTitleMaxW, 12.0f, 0.65f, 1.0f, 0xFF404040);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x0 = this.leftPos;
        int y0 = this.topPos;

        // Main dual-column atlas background (348x220)
        g.blit(TEX_PLAYER_LIMBS_BG, x0, y0, 0, 0, imageWidth, imageHeight, 512, 256);

        IBodyModificationCapability cap = getCap();
        IBodyDamageCapability lsoCap = getLsoCap();
        long gameTime = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
        boolean combatLocked = cap != null && cap.isInCombatLock(gameTime);

        // Left-panel header [3D] live preview toggle (114, 5, 16x12)
        int previewBtnX = x0 + 114;
        int previewBtnY = y0 + 5;
        boolean previewHovered = (mouseX - x0) >= 114 && (mouseX - x0) < 130 && (mouseY - y0) >= 5 && (mouseY - y0) < 17;
        g.fill(previewBtnX, previewBtnY, previewBtnX + 16, previewBtnY + 12,
                show3dPreview ? 0xFF1F3B4D : (previewHovered ? 0xFFD0C4AE : 0xFFB8AB94));
        drawBorder(g, previewBtnX, previewBtnY, 16, 12, show3dPreview ? 0xFF4CC9F0 : 0xFF6B5742);
        g.drawString(this.font, "3D", previewBtnX + 3, previewBtnY + 2, show3dPreview ? 0xFF4CC9F0 : 0xFF404040, false);

        // Left-panel header 12x12 toggle for amputated stump wireframe overlay
        boolean showStumpBox = cap == null || cap.isShowAmputatedOverlay();
        int stumpBtnX = x0 + 132;
        int stumpBtnY = y0 + 5;
        boolean stumpHovered = (mouseX - x0) >= 132 && (mouseX - x0) < 144 && (mouseY - y0) >= 5 && (mouseY - y0) < 17;
        g.fill(stumpBtnX, stumpBtnY, stumpBtnX + 12, stumpBtnY + 12, stumpHovered ? 0xFFD0C4AE : 0xFFB8AB94);
        drawBorder(g, stumpBtnX, stumpBtnY, 12, 12, showStumpBox ? 0xFFCC2222 : 0xFF6B5742);
        drawBorder(g, stumpBtnX + 3, stumpBtnY + 3, 6, 6, showStumpBox ? 0xFFCC2222 : 0xFF8C7E6A);

        if (show3dPreview && minecraft != null && minecraft.player != null) {
            // Sleek dark surgical preview chamber for live 3D GeckoLib prosthetic & stump inspection
            g.fill(x0 + 10, y0 + 24, x0 + 140, y0 + 180, 0xF0151A22);
            drawBorder(g, x0 + 10, y0 + 24, 130, 156, 0xFF3E566E);
            g.enableScissor(x0 + 11, y0 + 25, x0 + 139, y0 + 179);
            try {
                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        g, x0 + 75, y0 + 164, 56,
                        (float) (x0 + 75) - mouseX,
                        (float) (y0 + 95) - mouseY,
                        minecraft.player
                );
            } catch (Throwable ignored) {
            } finally {
                g.disableScissor();
            }
        } else {
            // Render seamless anatomical figure regions + outer dual-track bars
            for (LimbRegion region : limbRegions) {
                renderLimbRegion(g, x0, y0, region, cap, lsoCap, mouseX - x0, mouseY - y0, gameTime);
            }
        }

        // Bottom left legend (moved up inside parchment border)
        g.drawString(this.font, Component.translatable("gui.lsobodymod.legend.star"),
                x0 + 8, y0 + 185, 0xFF6B5742, false);
        Component secondLegend = (healContext != null && healContext.healingCharges > 0)
                ? Component.translatable("gui.lsobodymod.legend.bandage")
                : Component.translatable("gui.lsobodymod.legend.select");
        g.drawString(this.font, secondLegend, x0 + 8, y0 + 195, 0xFF6B5742, false);

        // Right operation panel (198px)
        renderRightOperationPanel(g, x0, y0, cap, mouseX - x0, mouseY - y0, gameTime, combatLocked);
    }

    private void renderLimbRegion(GuiGraphics g,
                                  int x0, int y0,
                                  LimbRegion region,
                                  @Nullable IBodyModificationCapability cap,
                                  @Nullable IBodyDamageCapability lsoCap,
                                  int relMouseX, int relMouseY,
                                  long gameTime) {
        int hx = x0 + region.x;
        int hy = y0 + region.y;

        LimbTrackType track = resolveTrack(cap, region);
        LimbState limbState = (cap != null && region.prostheticSlot != null) ? cap.getLimbState(region.prostheticSlot) : null;
        boolean starMarked = cap != null && cap.isStarMarked(region.bodyPart);
        boolean selected = region == selectedRegion;
        boolean hovered = region.contains(relMouseX, relMouseY);

        int rowY = switch (track) {
            case NATIVE_FLESH -> 0;
            case BIO_PROSTHETIC -> 44;
            case MECH_PROSTHETIC -> 88;
            case AMPUTATED -> 132;
        };
        if (region.prostheticSlot != null
                && region.prostheticSlot.isHand()
                && track != LimbTrackType.AMPUTATED
                && limbState != null
                && limbState.getProstheticStack().is(ModTags.Items.PROSTHETICS_ALIEN_HAND)) {
            rowY = 176;
        }

        // Seamless anatomical figure layer
        g.blit(TEX_ANATOMICAL_LAYERS, x0 + region.drawX, y0 + region.drawY,
                region.u, rowY + region.dy, region.drawW, region.drawH, 256, 256);

        // Torso core / organ node overlay after drawing chest
        if ("chest".equals(region.id) && hasAnyTorsoMount(cap)) {
            g.blit(TEX_ANATOMICAL_LAYERS, x0 + 61, y0 + 89, 28, 176, 28, 34, 256, 256);
        }

        // Hit / heal flash feedback
        if (flashCounters.getOrDefault(region.bodyPart, 0) > 0) {
            g.fill(hx, hy, hx + region.w, hy + region.h, 0x55FFFFFF);
        }

        // Highlight borders: Star-mark 9-slice, Selected cyan, Hovered soft blue
        if (starMarked) {
            int starU = (gameTime / 15) % 2 == 0 ? 0 : 32;
            blitNineSlice(g, TEX_STAR_MARK_FRAME, starU, 0, 24, 24, 4,
                    hx - 1, hy - 1, region.w + 2, region.h + 2, 128, 128);
        }
        if (selected) {
            drawBorder(g, hx, hy, region.w, region.h, 0xFF00B8D4);
        } else if (hovered) {
            drawBorder(g, hx, hy, region.w, region.h, 0xFF6488AA);
        }

        // Outer dual-track bars (barX, barY, barW)
        int bx = x0 + region.barX;
        int by1 = y0 + region.barY;
        int by2 = y0 + region.barY + 3;

        if (track == LimbTrackType.MECH_PROSTHETIC && limbState != null) {
            float durRatio = limbState.getMaxStructuralDurability() > 0.0f
                    ? limbState.getStructuralDurability() / limbState.getMaxStructuralDurability()
                    : 0.0f;
            float energyRatio = limbState.getMaxEnergy() > 0.0f
                    ? limbState.getEnergy() / limbState.getMaxEnergy()
                    : 0.0f;
            drawAtlasBar(g, bx, by1, region.barW, durRatio, 5);
            drawAtlasBar(g, bx, by2, region.barW, energyRatio, 6);

            // Malfunction badge (8x9) if durability or energy depleted
            if (limbState.getStructuralDurability() <= 0.0f || limbState.getEnergy() <= 0.0f) {
                int badgeU = (gameTime / 10) % 2 == 0 ? 0 : 10;
                g.blit(TEX_GUI_WIDGETS, hx + region.w - 8, hy, badgeU, 0, 8, 9, 256, 128);
            }
        } else if (track != LimbTrackType.AMPUTATED) {
            float hpRatio = lsoCap != null ? lsoCap.getBodyPartHealthRatio(region.bodyPart) : 1.0f;
            int hpIdx = hpRatio > 0.6f ? 1 : (hpRatio > 0.3f ? 2 : 3);
            drawAtlasBar(g, bx, by1, region.barW, hpRatio, hpIdx);

            float stabilityRatio = limbState != null ? limbState.getStability() / 100.0f : 1.0f;
            drawAtlasBar(g, bx, by2, region.barW, stabilityRatio, 4);
        } else {
            drawAtlasBar(g, bx, by1, region.barW, 0.0f, 0);
        }
    }

    private void renderRightOperationPanel(GuiGraphics g,
                                           int x0, int y0,
                                           @Nullable IBodyModificationCapability cap,
                                           int relMouseX, int relMouseY,
                                           long gameTime,
                                           boolean combatLocked) {
        int px = x0 + 158;
        int pw = 182;

        // Track-adaptive dark surgical blueprint / bio-monitor console backdrop (replaces plain vanilla gray slab)
        ItemStack activeTrackStack = ItemStack.EMPTY;
        if (cap != null) {
            if (selectedRegion.prostheticSlot != null) {
                activeTrackStack = cap.getLimbState(selectedRegion.prostheticSlot).getProstheticStack();
            }
            if (activeTrackStack.isEmpty()) {
                List<InterfaceSlot> previewSlots = getInterfaceSlotsFor(selectedRegion);
                if (!previewSlots.isEmpty()) {
                    InterfaceSlot previewSlot = previewSlots.contains(selectedInterfaceSlot) ? selectedInterfaceSlot : previewSlots.get(0);
                    activeTrackStack = cap.getOrganMount(previewSlot).getOrganStack();
                }
            }
        }
        IBodyTrackDefinition trackDef = BodyModApi.resolveTrackForStack(activeTrackStack, resolveTrack(cap, selectedRegion));
        int panelBg = trackDef != null ? trackDef.getPanelBgArgb() : 0xE61A2029;
        int accentCol = trackDef != null ? trackDef.getPrimaryColorArgb() : 0xFFD49A3A;
        g.fill(x0 + 154, y0 + 21, x0 + 344, y0 + 127, panelBg);
        drawBorder(g, x0 + 154, y0 + 21, 190, 106, accentCol);

        // Top header: selected part (leaves top-right clear for Inventory Profiles Next / Quark sort buttons)
        Component partName = getPartDisplayName(selectedRegion);
        drawFittedText(g, partName, px, y0 + 4.0f, 130.0f, 12.0f, 0.65f, 1.0f, 0xFF404040);

        // Dark surgical header row (y = 22..34): status left, Vanity [V]/[H] (296..314), & ★ toggle (317..339)
        if (combatLocked) {
            g.blit(TEX_PLAYER_LIMBS_BG, x0 + 157, y0 + 23, 0, 224, 136, 10, 512, 256);
            int sec = Math.max(1, (int) Math.ceil(cap.getCombatLockTicks() / 20.0));
            Component lockText = Component.translatable("gui.lsobodymod.combat_locked", sec);
            drawFittedText(g, lockText, x0 + 160.0f, y0 + 23.0f, 132.0f, 10.0f, 0.65f, 0.85f, 0xFFFFFFFF);
        } else {
            Component readyText = Component.translatable("gui.lsobodymod.surgery_ready");
            drawFittedText(g, readyText, x0 + 160.0f, y0 + 23.0f, 132.0f, 10.0f, 0.65f, 0.85f, 0xFF7CE8A0);
        }

        if (selectedRegion.prostheticSlot != null) {
            boolean vanityHidden = cap != null && cap.isSlotVanityHidden(selectedRegion.prostheticSlot);
            int vBtnX = x0 + 296;
            int vBtnY = y0 + 22;
            boolean vHover = relMouseX >= 296 && relMouseX < 314 && relMouseY >= 22 && relMouseY < 34;
            g.fill(vBtnX, vBtnY, vBtnX + 18, vBtnY + 12, vanityHidden ? 0xFF3A2424 : (vHover ? 0xFF354557 : 0xFF232D38));
            drawBorder(g, vBtnX, vBtnY, 18, 12, vanityHidden ? 0xFFCC5555 : accentCol);
            g.drawString(this.font, vanityHidden ? "H" : "V", vBtnX + 6, vBtnY + 2, vanityHidden ? 0xFFFF8888 : 0xFFDCEEF8, false);
        }

        boolean isStarred = cap != null && cap.isStarMarked(selectedRegion.bodyPart);
        int starBtnX = x0 + 317;
        int starBtnY = y0 + 22;
        g.blit(TEX_STAR_MARK_FRAME, starBtnX, starBtnY, isStarred ? 24 : 0, 32, 22, 12, 128, 128);

        // Interface slot selector tabs for selected part
        List<InterfaceSlot> availableIfaces = getInterfaceSlotsFor(selectedRegion);
        if (!availableIfaces.contains(selectedInterfaceSlot) && !availableIfaces.isEmpty()) {
            selectedInterfaceSlot = availableIfaces.get(0);
        }
        for (TabBounds tb : layoutInterfaceTabs(availableIfaces)) {
            boolean activeTab = tb.slot == selectedInterfaceSlot;
            g.fill(x0 + tb.x, y0 + tb.y, x0 + tb.x + tb.w, y0 + tb.y + tb.h, activeTab ? 0xFFD0C4AE : 0xFFB8AB94);
            drawBorder(g, x0 + tb.x, y0 + tb.y, tb.w, tb.h, activeTab ? 0xFF404040 : 0xFF6B5742);
            drawFittedCenteredText(g, interfaceDisplayName(tb.slot), x0 + tb.x + 2.0f, y0 + tb.y,
                    Math.max(4.0f, tb.w - 4.0f), tb.h, 0.65f, 1.0f, activeTab ? 0xFF404040 : 0xFF6B5742);
        }

        // Slot chain: [义肢槽] -> [接口槽] -> [器官槽] -> [独立能源/状态]
        LimbState limbState = (cap != null && selectedRegion.prostheticSlot != null)
                ? cap.getLimbState(selectedRegion.prostheticSlot) : null;
        OrganMountState mountState = (cap != null && !availableIfaces.isEmpty())
                ? cap.getOrganMount(selectedInterfaceSlot) : null;

        // 1. Prosthetic slot box (x = 158, y = 48, 36x26)
        renderChainSlotBox(g, x0 + 158, y0 + 48, 36, 26, 0,
                Component.translatable("gui.lsobodymod.slot.prosthetic"),
                limbState != null ? limbState.getProstheticStack() : ItemStack.EMPTY,
                selectedRegion.prostheticSlot != null);
        g.drawString(this.font, "→", x0 + 195, y0 + 57, 0xFF6B5742, false);

        // 2. Interface slot box (x = 202, y = 48, 36x26)
        renderChainSlotBox(g, x0 + 202, y0 + 48, 36, 26, 40,
                Component.translatable("gui.lsobodymod.slot.interface"),
                mountState != null ? mountState.getInterfaceStack() : ItemStack.EMPTY,
                !availableIfaces.isEmpty());
        g.drawString(this.font, "→", x0 + 239, y0 + 57, 0xFF6B5742, false);

        // 3. Organ slot box (x = 246, y = 48, 36x26)
        renderChainSlotBox(g, x0 + 246, y0 + 48, 36, 26, 80,
                Component.translatable("gui.lsobodymod.slot.organ"),
                mountState != null ? mountState.getOrganStack() : ItemStack.EMPTY,
                mountState != null && mountState.hasInterface());
        g.drawString(this.font, "→", x0 + 283, y0 + 57, 0xFF6B5742, false);

        // 4. Independent Energy / Bus Status box (x = 290, y = 48, 50x26)
        int statusX = x0 + 290;
        int statusY = y0 + 48;
        g.blit(TEX_GUI_WIDGETS, statusX, statusY, 120, 16, 50, 26, 256, 128);
        Component line1 = Component.translatable("gui.lsobodymod.power.status");
        Component line2 = Component.literal("---");
        float availSU = cap != null
                ? PowerAndCoreLogic.getAvailableSU(minecraft != null ? minecraft.player : null, cap)
                : 0.0f;
        float upkeepSU = cap != null ? PowerAndCoreLogic.getUpkeepSU(cap) : 0.0f;

        if (mountState != null && mountState.hasOrgan() && mountState.getOrganStack().getItem() instanceof CopperFluidSacItem && cap != null) {
            FluidStack fs = FluidSacHandler.getImplantedFluid(cap);
            int maxMb = FluidSacHandler.getDynamicMaxMb(minecraft != null ? minecraft.player : null, cap);
            line1 = fs.isEmpty() ? Component.translatable("gui.lsobodymod.power.fluid") : fs.getDisplayName();
            line2 = Component.literal(fs.getAmount() + "/" + maxMb + "mB");
        } else if (mountState != null && mountState.hasOrgan() && mountState.getOrganStack().getItem() instanceof FurnaceCoreItem) {
            line1 = Component.translatable("gui.lsobodymod.power.fuel");
            line2 = Component.literal(Math.round(mountState.getLocalEnergy()) + "/" + Math.round(mountState.getMaxLocalEnergy()));
        } else if (mountState != null && mountState.hasOrgan() && mountState.getOrganStack().is(ModItems.FLYWHEEL_ACCUMULATOR.get())) {
            line1 = Component.translatable("gui.lsobodymod.power.kinetic");
            line2 = Component.literal(Math.round(mountState.getLocalEnergy()) + "/" + Math.round(mountState.getMaxLocalEnergy()));
        } else if (mountState != null && mountState.hasOrgan() && mountState.getOrganStack().is(ModItems.BROOD_POUCH.get())) {
            line1 = Component.translatable("gui.lsobodymod.power.brood");
            line2 = Component.literal(Math.round(mountState.getLocalEnergy()) + "/" + Math.round(mountState.getMaxLocalEnergy()));
        } else if (mountState != null && mountState.hasOrgan() && mountState.getOrganStack().is(ModTags.Items.ORGANS_BIO)) {
            line1 = Component.translatable("gui.lsobodymod.power.stb");
            line2 = Component.literal(Math.round(mountState.getLocalStability()) + "%");
        } else if (limbState != null && limbState.getTrackType() == LimbTrackType.BIO_PROSTHETIC) {
            line1 = Component.translatable("gui.lsobodymod.power.stb");
            line2 = Component.literal(Math.round(limbState.getStability()) + "%");
        } else if (cap != null && cap.getFeBuffer() > 0) {
            line1 = Component.literal("FE");
            line2 = Component.literal(cap.getFeBuffer() + "/" + cap.getMaxFeBuffer());
        } else if (cap != null && cap.getMaxAirBuffer() > 0.0f) {
            line1 = Component.literal("Air");
            line2 = Component.literal(Math.round(cap.getAirBuffer()) + "/" + Math.round(cap.getMaxAirBuffer()));
        } else if (availSU > 0.0f) {
            line1 = Component.literal("SU");
            line2 = Component.literal(Math.round(availSU - upkeepSU) + "/" + Math.round(availSU));
        } else if (limbState != null && limbState.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            line1 = Component.translatable("gui.lsobodymod.power.pwr");
            line2 = Component.literal(Math.round(limbState.getEnergy()) + "/" + Math.round(limbState.getMaxEnergy()));
        } else if (cap != null) {
            float eff = PowerAndCoreLogic.getActiveCoreEfficiency(cap);
            line1 = Component.translatable("gui.lsobodymod.power.core");
            line2 = eff > 0.0f
                    ? Component.literal(Math.round(eff * 100.0f) + "%")
                    : Component.translatable("gui.lsobodymod.power.ind");
        }
        drawFittedText(g, line1, statusX + 3.0f, statusY + 3.0f, 44.0f, 10.0f, 0.65f, 0.75f, 0xFF6B5742);
        drawFittedText(g, line2, statusX + 3.0f, statusY + 13.0f, 44.0f, 10.0f, 0.65f, 0.75f, 0xFF404040);

        // Hold-to-Strip button (x = 158, y = 80, 182x18)
        int stripX = x0 + 158;
        int stripY = y0 + 80;
        boolean canStrip = selectedRegion.prostheticSlot != null
                && limbState != null
                && !limbState.isAmputated()
                && !combatLocked
                && (cap == null || SlotCompatibilityValidator.canStripProsthetic(cap, selectedRegion.prostheticSlot));
        float stripProgress = 0.0f;
        if (holdingStrip && canStrip) {
            long elapsed = Util.getMillis() - stripHoldStartMs;
            stripProgress = Math.min(1.0f, (float) elapsed / (float) STRIP_HOLD_DURATION_MS);
        }

        g.blit(TEX_GUI_WIDGETS, stripX, stripY, 0, 48, 182, 18, 256, 128);
        if (stripProgress > 0.0f) {
            int fillW = Math.round(182 * stripProgress);
            if (fillW > 0) {
                g.blit(TEX_GUI_WIDGETS, stripX, stripY, 0, 68, fillW, 18, 256, 128);
            }
        }
        Component stripLabel;
        if (selectedRegion.prostheticSlot == null) {
            stripLabel = Component.translatable("gui.lsobodymod.strip.cannot_strip");
        } else if (limbState != null && limbState.isAmputated()) {
            stripLabel = Component.translatable("gui.lsobodymod.strip.amputated");
        } else if (combatLocked) {
            stripLabel = Component.translatable("gui.lsobodymod.strip.combat_locked");
        } else if (limbState != null && limbState.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            stripLabel = Component.translatable("gui.lsobodymod.strip.detach_mech");
        } else {
            stripLabel = Component.translatable("gui.lsobodymod.strip.self_harm");
        }
        drawFittedCenteredText(g, stripLabel, stripX + 5.0f, stripY, 172.0f, 18.0f, 0.65f, 1.0f,
                canStrip ? 0xFFAA2222 : 0xFF6B5742);

        // Quick Care Buttons (y = 104, 4 buttons x 44px)
        drawCareButton(g, x0 + 158, y0 + 104, 44, 18, Component.translatable("gui.lsobodymod.care.bandage"), relMouseX, relMouseY);
        drawCareButton(g, x0 + 204, y0 + 104, 44, 18, Component.translatable("gui.lsobodymod.care.stabilize"), relMouseX, relMouseY);
        drawCareButton(g, x0 + 250, y0 + 104, 44, 18, Component.translatable("gui.lsobodymod.care.repair"), relMouseX, relMouseY);
        drawCareButton(g, x0 + 296, y0 + 104, 44, 18, Component.translatable("gui.lsobodymod.care.charge"), relMouseX, relMouseY);
    }

    private void renderChainSlotBox(GuiGraphics g, int x, int y, int w, int h, int atlasU,
                                    Component label, ItemStack stack, boolean enabled) {
        g.blit(TEX_GUI_WIDGETS, x, y, atlasU, 16, w, h, 256, 128);
        if (!stack.isEmpty()) {
            g.renderItem(stack, x + (w - 16) / 2, y + (h - 16) / 2);
            g.renderItemDecorations(this.font, stack, x + (w - 16) / 2, y + (h - 16) / 2);
        } else {
            drawFittedCenteredText(g, label, x + 2.0f, y, w - 4.0f, h, 0.65f, 0.75f,
                    enabled ? 0xFF606060 : 0xFF9A8D7A);
        }
    }

    private void drawCareButton(GuiGraphics g, int x, int y, int w, int h, Component label, int relMouseX, int relMouseY) {
        int rx = x - this.leftPos;
        int ry = y - this.topPos;
        boolean hovered = relMouseX >= rx && relMouseX < rx + w && relMouseY >= ry && relMouseY < ry + h;
        g.blit(TEX_GUI_WIDGETS, x, y, hovered ? 48 : 0, 90, w, h, 256, 128);
        drawFittedCenteredText(g, label, x + 3.0f, y, w - 6.0f, h, 0.65f, 1.0f, 0xFF404040);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        super.renderTooltip(g, mouseX, mouseY);
        int relX = mouseX - this.leftPos;
        int relY = mouseY - this.topPos;

        IBodyModificationCapability cap = getCap();
        IBodyDamageCapability lsoCap = getLsoCap();

        if (relX >= 132 && relX < 144 && relY >= 5 && relY < 17) {
            boolean showStumpBox = cap == null || cap.isShowAmputatedOverlay();
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable(showStumpBox ? "gui.lsobodymod.stump_box.on" : "gui.lsobodymod.stump_box.off")
                            .withStyle(showStumpBox ? ChatFormatting.RED : ChatFormatting.GRAY),
                    Component.translatable("gui.lsobodymod.stump_box.tip").withStyle(ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
            return;
        }

        if (relX >= 114 && relX < 130 && relY >= 5 && relY < 17) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatableWithFallback(
                            show3dPreview ? "gui.lsobodymod.preview_3d.off" : "gui.lsobodymod.preview_3d.on",
                            show3dPreview ? "Switch to 2D Anatomical Diagram" : "Switch to 3D Live Preview"
                    ).withStyle(ChatFormatting.AQUA)
            ), mouseX, mouseY);
            return;
        }
        if (selectedRegion.prostheticSlot != null && relX >= 296 && relX < 314 && relY >= 22 && relY < 34) {
            boolean vanityHidden = cap != null && cap.isSlotVanityHidden(selectedRegion.prostheticSlot);
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatableWithFallback(
                            vanityHidden ? "gui.lsobodymod.vanity.hidden" : "gui.lsobodymod.vanity.visible",
                            vanityHidden ? "Vanity: Prosthetic Hidden (Click to Show)" : "Vanity: Prosthetic Visible (Click to Hide)"
                    ).withStyle(vanityHidden ? ChatFormatting.RED : ChatFormatting.AQUA)
            ), mouseX, mouseY);
            return;
        }
        if (relX >= 317 && relX < 339 && relY >= 22 && relY < 34) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable("gui.lsobodymod.legend.star").withStyle(ChatFormatting.GOLD)
            ), mouseX, mouseY);
            return;
        }

        if (!show3dPreview) {
            for (LimbRegion region : limbRegions) {
                if (region.contains(relX, relY)) {
                    g.renderComponentTooltip(this.font, buildLimbTooltip(region, cap, lsoCap), mouseX, mouseY);
                    return;
                }
            }
        }

        // Right-side slot chain tooltips (y = 48..74)
        if (relY >= 48 && relY < 74 && cap != null) {
            if (relX >= 158 && relX < 194 && selectedRegion.prostheticSlot != null) {
                LimbState limbState = cap.getLimbState(selectedRegion.prostheticSlot);
                if (!limbState.getProstheticStack().isEmpty()) {
                    g.renderTooltip(this.font, limbState.getProstheticStack(), mouseX, mouseY);
                } else {
                    g.renderComponentTooltip(this.font,
                            List.of(Component.translatableWithFallback(
                                    "gui.lsobodymod.slot_hint.prosthetic",
                                    "Prosthetic Slot (Click with item to install)").withStyle(ChatFormatting.GRAY)),
                            mouseX, mouseY);
                }
                return;
            }
            List<InterfaceSlot> availableIfaces = getInterfaceSlotsFor(selectedRegion);
            if (!availableIfaces.isEmpty()) {
                OrganMountState mountState = cap.getOrganMount(selectedInterfaceSlot);
                if (relX >= 202 && relX < 238) {
                    if (mountState.hasInterface()) {
                        g.renderTooltip(this.font, mountState.getInterfaceStack(), mouseX, mouseY);
                    } else {
                        g.renderComponentTooltip(this.font,
                                List.of(Component.translatableWithFallback(
                                        "gui.lsobodymod.slot_hint.interface",
                                        "Interface Slot (Left-click install, Right-click remove)").withStyle(ChatFormatting.GRAY)),
                                mouseX, mouseY);
                    }
                    return;
                }
                if (relX >= 246 && relX < 282) {
                    if (mountState.hasOrgan()) {
                        g.renderTooltip(this.font, mountState.getOrganStack(), mouseX, mouseY);
                    } else {
                        g.renderComponentTooltip(this.font,
                                List.of(Component.translatableWithFallback(
                                        "gui.lsobodymod.slot_hint.organ",
                                        "Organ Slot (Left-click install, Right-click remove)").withStyle(ChatFormatting.GRAY)),
                                mouseX, mouseY);
                    }
                    return;
                }
                if (relX >= 290 && relX < 340 && mountState.hasOrgan()) {
                    ItemStack organ = mountState.getOrganStack();
                    if (organ.getItem() instanceof FurnaceCoreItem) {
                        g.renderComponentTooltip(this.font,
                                List.of(Component.translatable("gui.lsobodymod.slot_hint.feed_fuel").withStyle(ChatFormatting.GOLD)),
                                mouseX, mouseY);
                        return;
                    }
                    if (organ.getItem() instanceof CopperFluidSacItem) {
                        FluidStack fs = FluidSacHandler.getImplantedFluid(cap);
                        int maxMb = FluidSacHandler.getDynamicMaxMb(minecraft != null ? minecraft.player : null, cap);
                        List<Component> lines = new ArrayList<>();
                        if (fs.isEmpty()) {
                            lines.add(Component.translatable("tooltip.lsobodymod.copper_fluid_sac.empty", maxMb).withStyle(ChatFormatting.GRAY));
                        } else {
                            lines.add(Component.translatable("tooltip.lsobodymod.copper_fluid_sac.filled",
                                    fs.getDisplayName(), fs.getAmount(), maxMb).withStyle(ChatFormatting.AQUA));
                        }
                        lines.add(Component.translatable("gui.lsobodymod.slot_hint.feed_fluid").withStyle(ChatFormatting.DARK_AQUA));
                        g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                        return;
                    }
                    if (organ.getItem() instanceof PneumaticCoreItem) {
                        g.renderComponentTooltip(this.font,
                                List.of(Component.translatable("gui.lsobodymod.slot_hint.feed_air").withStyle(ChatFormatting.AQUA)),
                                mouseX, mouseY);
                        return;
                    }
                    if (organ.getItem() instanceof ElectricCoreItem) {
                        g.renderComponentTooltip(this.font,
                                List.of(Component.translatable("gui.lsobodymod.slot_hint.feed_fe").withStyle(ChatFormatting.LIGHT_PURPLE)),
                                mouseX, mouseY);
                        return;
                    }
                    if (organ.is(ModTags.Items.ORGANS_BIO)) {
                        List<Component> bioHints = new ArrayList<>();
                        bioHints.add(Component.translatable("gui.lsobodymod.tooltip.stability",
                                String.format("%.1f", mountState.getLocalStability())).withStyle(ChatFormatting.AQUA));
                        bioHints.add(Component.translatable("gui.lsobodymod.slot_hint.feed_bio_stb").withStyle(ChatFormatting.GREEN));
                        if (organ.is(ModItems.ABYSSAL_MAW.get())) {
                            bioHints.add(Component.translatable("gui.lsobodymod.slot_hint.feed_maw").withStyle(ChatFormatting.DARK_PURPLE));
                        }
                        g.renderComponentTooltip(this.font, bioHints, mouseX, mouseY);
                        return;
                    }
                }
            }
        }
    }

    private List<Component> buildLimbTooltip(LimbRegion region,
                                             @Nullable IBodyModificationCapability cap,
                                             @Nullable IBodyDamageCapability lsoCap) {
        List<Component> lines = new ArrayList<>();
        LimbTrackType track = resolveTrack(cap, region);
        LimbState limbState = (cap != null && region.prostheticSlot != null) ? cap.getLimbState(region.prostheticSlot) : null;
        boolean starMarked = cap != null && cap.isStarMarked(region.bodyPart);

        Component baseTitle = getPartDisplayName(region);
        Component title = starMarked
                ? Component.empty().append(baseTitle).append(" ★")
                : baseTitle;
        lines.add(title.copy().withStyle(starMarked ? ChatFormatting.GOLD : ChatFormatting.WHITE));
        Component trackName = Component.translatable("gui.lsobodymod.track." + track.name().toLowerCase(java.util.Locale.ROOT));
        lines.add(Component.translatable("gui.lsobodymod.tooltip.track", trackName).withStyle(ChatFormatting.GRAY));

        if (limbState != null && !limbState.getProstheticStack().isEmpty()) {
            lines.add(Component.translatable("gui.lsobodymod.tooltip.prosthetic", limbState.getProstheticStack().getHoverName())
                    .withStyle(ChatFormatting.YELLOW));
        }

        if (region.prostheticSlot != null && region.prostheticSlot.isHand() && cap != null) {
            if (track == LimbTrackType.AMPUTATED) {
                lines.add(Component.translatable("gui.lsobodymod.hand.amputated")
                        .withStyle(ChatFormatting.RED));
            } else {
                boolean dexterous = SlotCompatibilityValidator.isHandDexterous(cap, region.prostheticSlot);
                lines.add(Component.translatable(dexterous ? "gui.lsobodymod.hand.dexterous" : "gui.lsobodymod.hand.alien")
                        .withStyle(dexterous ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE));
            }
        }

        if (track == LimbTrackType.MECH_PROSTHETIC && limbState != null) {
            lines.add(Component.translatable("gui.lsobodymod.tooltip.durability",
                    String.format("%.1f", limbState.getStructuralDurability()),
                    String.format("%.1f", limbState.getMaxStructuralDurability()))
                    .withStyle(ChatFormatting.YELLOW));
            float coreEff = cap != null ? PowerAndCoreLogic.getMechCoreEfficiency(cap) : 0.0f;
            Component powerSrc = coreEff > 0.0f
                    ? Component.empty().append(Component.translatable("gui.lsobodymod.power.core"))
                            .append(" " + Math.round(coreEff * 100.0f) + "%")
                    : Component.translatable("gui.lsobodymod.power.ind");
            lines.add(Component.translatable("gui.lsobodymod.tooltip.energy",
                    String.format("%.1f", limbState.getEnergy()),
                    String.format("%.1f", limbState.getMaxEnergy()),
                    powerSrc)
                    .withStyle(ChatFormatting.AQUA));
        } else if (track != LimbTrackType.AMPUTATED) {
            if (lsoCap != null) {
                float maxHp = lsoCap.getBodyPartMaxHealth(region.bodyPart);
                float dmg = lsoCap.getBodyPartDamage(region.bodyPart);
                float hp = Math.max(0.0f, maxHp - dmg);
                lines.add(Component.translatable("gui.lsobodymod.tooltip.hp",
                        String.format("%.1f", hp), String.format("%.1f", maxHp))
                        .withStyle(ChatFormatting.GREEN));
            }
            if (limbState != null) {
                lines.add(Component.translatable("gui.lsobodymod.tooltip.stability",
                        String.format("%.1f", limbState.getStability()))
                        .withStyle(ChatFormatting.AQUA));
            }
        }

        if (cap != null) {
            for (InterfaceSlot iSlot : getInterfaceSlotsFor(region)) {
                OrganMountState mount = cap.getOrganMount(iSlot);
                if (mount.hasInterface() || mount.hasOrgan()) {
                    String ifaceName = mount.hasInterface() ? mount.getInterfaceStack().getHoverName().getString() : "-";
                    String organName = mount.hasOrgan() ? mount.getOrganStack().getHoverName().getString() : "-";
                    String energySuffix = mount.hasOrgan() && mount.getMaxLocalEnergy() > 0.0f
                            ? String.format(" (%.0f/%.0f)", mount.getLocalEnergy(), mount.getMaxLocalEnergy())
                            : "";
                    lines.add(Component.empty().append(interfaceDisplayName(iSlot))
                            .append(": " + ifaceName + " → " + organName + energySuffix)
                            .withStyle(ChatFormatting.DARK_AQUA));
                }
            }
        }

        if (healContext != null && healContext.healingCharges > 0) {
            LimbTrackType primaryTrack = resolvePrimaryTrack(cap, region.bodyPart);
            if (primaryTrack == LimbTrackType.MECH_PROSTHETIC) {
                lines.add(Component.translatableWithFallback(
                        "gui.lsobodymod.heal_mech_blocked",
                        "Mechanical limb cannot be healed with biological medicine!")
                        .withStyle(ChatFormatting.RED));
            } else if (primaryTrack == LimbTrackType.AMPUTATED) {
                lines.add(Component.translatableWithFallback(
                        "gui.lsobodymod.heal_amputated_blocked",
                        "Amputated limb cannot be healed!")
                        .withStyle(ChatFormatting.RED));
            } else {
                lines.add(Component.translatableWithFallback(
                        "gui.lsobodymod.heal_click_hint",
                        "Click to apply healing item (%s left)",
                        healContext.healingCharges)
                        .withStyle(ChatFormatting.GREEN));
            }
        }
        return lines;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int relX = (int) mouseX - this.leftPos;
        int relY = (int) mouseY - this.topPos;

        // 0a. Left-panel header [3D] live preview toggle (114, 5, 16x12)
        if (button == 0 && relX >= 114 && relX < 130 && relY >= 5 && relY < 17) {
            this.show3dPreview = !this.show3dPreview;
            return true;
        }

        // 0b. Left-panel header stump-box toggle (132, 5, 12x12)
        if (button == 0 && relX >= 132 && relX < 144 && relY >= 5 && relY < 17) {
            ModNetwork.sendToServer(GuiActionPacket.toggleAmputatedOverlay());
            return true;
        }

        // 0c. Right-panel header [V]/[H] per-slot Vanity visibility toggle (296, 22, 18x12)
        if (button == 0 && selectedRegion.prostheticSlot != null && relX >= 296 && relX < 314 && relY >= 22 && relY < 34) {
            ModNetwork.sendToServer(GuiActionPacket.toggleVanitySlot(selectedRegion.prostheticSlot));
            return true;
        }

        // 1. Left column limb clicks (disabled during 3D preview to prevent clicking invisible hitboxes)
        if (!show3dPreview) {
            for (LimbRegion region : limbRegions) {
                if (region.contains(relX, relY)) {
                    this.selectedRegion = region;
                    List<InterfaceSlot> slots = getInterfaceSlotsFor(region);
                    if (!slots.isEmpty()) {
                        this.selectedInterfaceSlot = slots.get(0);
                    }
                    if (button == 0 && healContext != null && healContext.healingCharges > 0) {
                        tryApplyLsoHeal(region);
                    }
                    return true;
                }
            }
        }

        // 2. ★ Star-mark toggle button (317, 22, 22x12)
        if (button == 0 && relX >= 317 && relX < 339 && relY >= 22 && relY < 34) {
            ModNetwork.sendToServer(GuiActionPacket.toggleStarMark(selectedRegion.bodyPart));
            return true;
        }

        // 3. Interface slot selector tabs
        List<InterfaceSlot> availableIfaces = getInterfaceSlotsFor(selectedRegion);
        for (TabBounds tb : layoutInterfaceTabs(availableIfaces)) {
            if (tb.contains(relX, relY)) {
                this.selectedInterfaceSlot = tb.slot;
                return true;
            }
        }

        // 4. Slot chain clicks (y = 48..74)
        if (relY >= 48 && relY < 74) {
            ItemStack carried = this.menu.getCarried();
            if (relX >= 158 && relX < 194 && selectedRegion.prostheticSlot != null && !carried.isEmpty()) {
                ModNetwork.sendToServer(GuiActionPacket.ofLimb(GuiActionPacket.Action.INSTALL_PROSTHETIC, selectedRegion.prostheticSlot));
                return true;
            }
            if (relX >= 202 && relX < 238 && !availableIfaces.isEmpty()) {
                if (!carried.isEmpty() && button == 0) {
                    ModNetwork.sendToServer(GuiActionPacket.ofInterface(GuiActionPacket.Action.INSTALL_INTERFACE, selectedInterfaceSlot));
                } else if (button == 1) {
                    ModNetwork.sendToServer(GuiActionPacket.ofInterface(GuiActionPacket.Action.REMOVE_INTERFACE, selectedInterfaceSlot));
                }
                return true;
            }
            if (relX >= 246 && relX < 282 && !availableIfaces.isEmpty()) {
                if (!carried.isEmpty() && button == 0) {
                    ModNetwork.sendToServer(GuiActionPacket.ofInterface(GuiActionPacket.Action.INSTALL_ORGAN, selectedInterfaceSlot));
                } else if (button == 1) {
                    ModNetwork.sendToServer(GuiActionPacket.ofInterface(GuiActionPacket.Action.REMOVE_ORGAN, selectedInterfaceSlot));
                }
                return true;
            }
            if (relX >= 290 && relX < 340 && !availableIfaces.isEmpty() && !carried.isEmpty() && button == 0) {
                ModNetwork.sendToServer(GuiActionPacket.ofInterface(GuiActionPacket.Action.FEED_ORGAN_RESOURCE, selectedInterfaceSlot));
                return true;
            }
        }

        // 5. Hold-to-strip button (158..340, 80..98)
        if (button == 0 && relX >= 158 && relX < 340 && relY >= 80 && relY < 98) {
            this.holdingStrip = true;
            this.stripHoldStartMs = Util.getMillis();
            return true;
        }

        // 6. Quick Care buttons (y = 104..122)
        if (button == 0 && relY >= 104 && relY < 122) {
            if (relX >= 158 && relX < 202) {
                ModNetwork.sendToServer(GuiActionPacket.care(GuiActionPacket.Action.CARE_BANDAGE,
                        selectedRegion.bodyPart, selectedRegion.prostheticSlot, null));
                return true;
            }
            if (relX >= 204 && relX < 248 && (selectedRegion.prostheticSlot != null || !availableIfaces.isEmpty())) {
                ModNetwork.sendToServer(GuiActionPacket.care(GuiActionPacket.Action.CARE_STABILIZE,
                        selectedRegion.bodyPart, selectedRegion.prostheticSlot,
                        availableIfaces.isEmpty() ? null : selectedInterfaceSlot));
                return true;
            }
            if (relX >= 250 && relX < 294 && selectedRegion.prostheticSlot != null) {
                ModNetwork.sendToServer(GuiActionPacket.care(GuiActionPacket.Action.CARE_WRENCH_REPAIR,
                        selectedRegion.bodyPart, selectedRegion.prostheticSlot, null));
                return true;
            }
            if (relX >= 296 && relX < 340) {
                ModNetwork.sendToServer(GuiActionPacket.care(GuiActionPacket.Action.CARE_RECHARGE,
                        selectedRegion.bodyPart, selectedRegion.prostheticSlot,
                        availableIfaces.isEmpty() ? null : selectedInterfaceSlot));
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.holdingStrip) {
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;
            if (relX >= 158 && relX < 340 && relY >= 80 && relY < 98
                    && Util.getMillis() - this.stripHoldStartMs >= STRIP_HOLD_DURATION_MS
                    && selectedRegion.prostheticSlot != null) {
                IBodyModificationCapability cap = getCap();
                long gameTime = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
                if (cap != null && !cap.isInCombatLock(gameTime)
                        && SlotCompatibilityValidator.canStripProsthetic(cap, selectedRegion.prostheticSlot)) {
                    ModNetwork.sendToServer(GuiActionPacket.ofLimb(GuiActionPacket.Action.STRIP_LIMB, selectedRegion.prostheticSlot));
                }
            }
            this.holdingStrip = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void tryApplyLsoHeal(LimbRegion region) {
        if (healContext == null || healContext.healingCharges <= 0 || minecraft == null || minecraft.player == null) {
            return;
        }
        ItemStack held = healContext.hand != null ? minecraft.player.getItemInHand(healContext.hand) : ItemStack.EMPTY;
        ResourceLocation heldKey = !held.isEmpty() ? ForgeRegistries.ITEMS.getKey(held.getItem()) : null;
        if (heldKey == null || !heldKey.toString().equals(healContext.itemRegistryName)) {
            healContext = null;
            return;
        }

        IBodyModificationCapability cap = getCap();
        LimbTrackType track = resolvePrimaryTrack(cap, region.bodyPart);
        if (track == LimbTrackType.MECH_PROSTHETIC) {
            minecraft.player.displayClientMessage(Component.translatable("message.lsobodymod.mech_limb_no_heal"), true);
            return;
        }
        if (track == LimbTrackType.AMPUTATED) {
            minecraft.player.displayClientMessage(Component.translatable("message.lsobodymod.amputated_no_heal"), true);
            return;
        }
        IBodyDamageCapability lsoCap = getLsoCap();
        if (lsoCap == null || lsoCap.getBodyPartDamage(region.bodyPart) <= 0.0f) {
            return;
        }

        BodyPartHealingTimeMessage.sendToServer(
                region.bodyPart,
                healContext.itemRegistryName,
                healContext.hand,
                healContext.consumeItem,
                healContext.applyEffect
        );
        healContext.healingCharges--;
        if (healContext.healingCharges <= 0) {
            healContext = null;
        }
    }

    // --- Helpers ---

    @Nullable
    private IBodyModificationCapability getCap() {
        if (minecraft == null || minecraft.player == null) {
            return null;
        }
        return BodyModificationProvider.get(minecraft.player).resolve().orElse(null);
    }

    @Nullable
    private IBodyDamageCapability getLsoCap() {
        if (minecraft == null || minecraft.player == null) {
            return null;
        }
        return CapabilityUtil.getBodyDamageCapability(minecraft.player);
    }

    private static LimbTrackType resolveTrack(@Nullable IBodyModificationCapability cap, LimbRegion region) {
        if (cap == null) {
            return LimbTrackType.NATIVE_FLESH;
        }
        if (region.prostheticSlot != null) {
            return cap.getLimbState(region.prostheticSlot).getTrackType();
        }
        return cap.getBodyPartTrack(region.bodyPart);
    }

    private static LimbTrackType resolvePrimaryTrack(@Nullable IBodyModificationCapability cap, BodyPartEnum part) {
        if (cap == null || part == null) {
            return LimbTrackType.NATIVE_FLESH;
        }
        ProstheticSlot primarySlot = switch (part) {
            case LEFT_ARM -> ProstheticSlot.LEFT_ARM;
            case RIGHT_ARM -> ProstheticSlot.RIGHT_ARM;
            case LEFT_LEG -> ProstheticSlot.LEFT_LEG;
            case RIGHT_LEG -> ProstheticSlot.RIGHT_LEG;
            case LEFT_FOOT -> ProstheticSlot.LEFT_FOOT;
            case RIGHT_FOOT -> ProstheticSlot.RIGHT_FOOT;
            default -> null;
        };
        if (primarySlot != null) {
            return cap.getLimbState(primarySlot).getTrackType();
        }
        return cap.getBodyPartTrack(part);
    }

    private static List<InterfaceSlot> getInterfaceSlotsFor(LimbRegion region) {
        List<InterfaceSlot> list = new ArrayList<>();
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            if (region.prostheticSlot != null && region.prostheticSlot.isHand()) {
                continue;
            }
            if (slot.getBodyPart() == region.bodyPart) {
                list.add(slot);
            }
        }
        return list;
    }

    private static Component getPartDisplayName(LimbRegion region) {
        return Component.translatable("gui.lsobodymod.part." + region.id);
    }

    private static Component interfaceDisplayName(InterfaceSlot slot) {
        String key = switch (slot) {
            case EYE -> "gui.lsobodymod.iface.eye";
            case EAR -> "gui.lsobodymod.iface.ear";
            case LEFT_SHOULDER, RIGHT_SHOULDER -> "gui.lsobodymod.iface.shoulder";
            case LEFT_FOREARM, RIGHT_FOREARM -> "gui.lsobodymod.iface.forearm";
            case CHEST -> "gui.lsobodymod.iface.chest";
            case LEFT_ABDOMEN -> "gui.lsobodymod.iface.left_abdomen";
            case RIGHT_ABDOMEN -> "gui.lsobodymod.iface.right_abdomen";
            case BACK -> "gui.lsobodymod.iface.back";
        };
        return Component.translatable(key);
    }

    private List<TabBounds> layoutInterfaceTabs(List<InterfaceSlot> slots) {
        List<TabBounds> result = new ArrayList<>();
        if (slots.isEmpty()) {
            return result;
        }
        int gap = 2;
        int maxTotalW = 182 - gap * (slots.size() - 1);
        int[] natW = new int[slots.size()];
        int sumNatW = 0;
        for (int i = 0; i < slots.size(); i++) {
            natW[i] = Math.max(24, this.font.width(interfaceDisplayName(slots.get(i))) + 8);
            sumNatW += natW[i];
        }
        int curX = 158;
        for (int i = 0; i < slots.size(); i++) {
            int w = sumNatW <= maxTotalW
                    ? natW[i]
                    : Math.max(18, (natW[i] * maxTotalW) / Math.max(1, sumNatW));
            if (curX + w > 158 + 182) {
                w = Math.max(12, 158 + 182 - curX);
            }
            result.add(new TabBounds(slots.get(i), curX, 36, w, 10));
            curX += w + gap;
        }
        return result;
    }

    private void drawFittedText(GuiGraphics g, Component text, float x, float y,
                                float maxW, float boxH, float minScale, float maxScale, int color) {
        int rawW = this.font.width(text);
        float scale = (rawW * maxScale <= maxW) ? maxScale : Math.max(minScale, maxW / Math.max(1, rawW));
        float drawY = y + (boxH - this.font.lineHeight * scale) / 2.0f;
        if (rawW * scale > maxW + 0.5f) {
            int ellipsisW = this.font.width("...");
            int availUnscaled = Math.max(0, (int) Math.floor(maxW / scale) - ellipsisW);
            String truncated = this.font.plainSubstrByWidth(text.getString(), availUnscaled) + "...";
            drawScaledString(g, Component.literal(truncated), x, drawY, scale, color);
        } else {
            drawScaledString(g, text, x, drawY, scale, color);
        }
    }

    private void drawFittedCenteredText(GuiGraphics g, Component text, float x, float y,
                                        float maxW, float boxH, float minScale, float maxScale, int color) {
        int rawW = this.font.width(text);
        float scale = (rawW * maxScale <= maxW) ? maxScale : Math.max(minScale, maxW / Math.max(1, rawW));
        float drawY = y + (boxH - this.font.lineHeight * scale) / 2.0f;
        if (rawW * scale > maxW + 0.5f) {
            int ellipsisW = this.font.width("...");
            int availUnscaled = Math.max(0, (int) Math.floor(maxW / scale) - ellipsisW);
            String truncated = this.font.plainSubstrByWidth(text.getString(), availUnscaled) + "...";
            float actualW = this.font.width(truncated) * scale;
            drawScaledString(g, Component.literal(truncated), x + Math.max(0.0f, (maxW - actualW) / 2.0f), drawY, scale, color);
        } else {
            float actualW = rawW * scale;
            drawScaledString(g, text, x + Math.max(0.0f, (maxW - actualW) / 2.0f), drawY, scale, color);
        }
    }

    private void drawScaledString(GuiGraphics g, Component text, float x, float y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(this.font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private static boolean hasAnyTorsoMount(@Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{
                InterfaceSlot.CHEST, InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN,
                InterfaceSlot.BACK}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasInterface() || mount.hasOrgan()) {
                return true;
            }
        }
        return false;
    }

    private static void drawAtlasBar(GuiGraphics g, int x, int y, int w, float ratio, int barIndex) {
        float clamped = Math.max(0.0f, Math.min(1.0f, ratio));
        drawBorder(g, x - 1, y - 1, w + 2, 4, 0xFF3B3228);
        g.blit(TEX_DUAL_TRACK_BARS, x, y, 0, 0, w, 2, 128, 64);
        int fillW = Math.round(w * clamped);
        if (fillW > 0 && barIndex > 0) {
            g.blit(TEX_DUAL_TRACK_BARS, x, y, 0, barIndex * 4, fillW, 2, 128, 64);
        }
    }

    private static void blitNineSlice(GuiGraphics g, ResourceLocation tex,
                                      int u, int v, int srcW, int srcH, int border,
                                      int x, int y, int dstW, int dstH,
                                      int texW, int texH) {
        int innerSrcW = srcW - border * 2;
        int innerSrcH = srcH - border * 2;
        int innerDstW = Math.max(0, dstW - border * 2);
        int innerDstH = Math.max(0, dstH - border * 2);

        // Corners
        g.blit(tex, x, y, u, v, border, border, texW, texH);
        g.blit(tex, x + dstW - border, y, u + srcW - border, v, border, border, texW, texH);
        g.blit(tex, x, y + dstH - border, u, v + srcH - border, border, border, texW, texH);
        g.blit(tex, x + dstW - border, y + dstH - border, u + srcW - border, v + srcH - border, border, border, texW, texH);

        // Top & bottom edges
        for (int dx = 0; dx < innerDstW; dx += innerSrcW) {
            int segW = Math.min(innerSrcW, innerDstW - dx);
            g.blit(tex, x + border + dx, y, u + border, v, segW, border, texW, texH);
            g.blit(tex, x + border + dx, y + dstH - border, u + border, v + srcH - border, segW, border, texW, texH);
        }
        // Left & right edges
        for (int dy = 0; dy < innerDstH; dy += innerSrcH) {
            int segH = Math.min(innerSrcH, innerDstH - dy);
            g.blit(tex, x, y + border + dy, u, v + border, border, segH, texW, texH);
            g.blit(tex, x + dstW - border, y + border + dy, u + srcW - border, v + border, border, segH, texW, texH);
        }
    }

    private static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }
}
