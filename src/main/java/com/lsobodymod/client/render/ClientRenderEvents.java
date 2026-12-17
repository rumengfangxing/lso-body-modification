package com.lsobodymod.client.render;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.client.ToolHandClientHelper;
import com.lsobodymod.compat.playeranim.PlayerAnimBridge;
import com.lsobodymod.compat.tacz.TaczCompat;
import com.lsobodymod.data.CraftedProstheticMaterialManager;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/**
 * Registers {@link BodyModRenderLayer} on both {@code "default"} and {@code "slim"} player skins,
 * hides native {@link PlayerModel} limbs when amputated or replaced by prosthetics,
 * and hooks first-person arm/hand rendering with automatic TACZ firearm yield.
 */
public final class ClientRenderEvents {
    private ClientRenderEvents() {
    }

    @Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        private ModBusEvents() {
        }

        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : new String[]{"default", "slim"}) {
                LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer =
                        event.getSkin(skin);
                if (renderer != null) {
                    renderer.addLayer(new BodyModRenderLayer(renderer, false));
                    renderer.addLayer(new BodyModRenderLayer(renderer, true));
                }
            }
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) rm -> {
                BodyModRenderLayer.clearGeoCache();
                PlayerAnimBridge.clearCache();
            });
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(PlayerAnimBridge::init);
        }

        @SubscribeEvent
        public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
            event.register(
                    (stack, tintIndex) -> {
                        if (tintIndex != 0) {
                            return -1;
                        }
                        String matId = CraftedProstheticItem.getMaterialId(stack);
                        var mat = CraftedProstheticMaterialManager.get(matId);
                        return mat != null ? mat.tintColor() : -1;
                    },
                    ModItems.CRAFTED_PROSTHETIC_ARM.get(),
                    ModItems.CRAFTED_PROSTHETIC_HAND.get(),
                    ModItems.CRAFTED_PROSTHETIC_LEG.get(),
                    ModItems.CRAFTED_PROSTHETIC_FOOT.get()
            );
        }

        @SubscribeEvent
        public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
            Map<ResourceLocation, BakedModel> models = event.getModels();
            for (Item proxyItem : new Item[]{
                    ModItems.BOUND_ALIEN_HAND.get(),
                    ModItems.BOUND_HEAVY_FIST.get(),
                    ModItems.BOUND_SAW_CLEAVER.get(),
                    ModItems.BOUND_MECH_TOOL.get()
            }) {
                ResourceLocation key = ForgeRegistries.ITEMS.getKey(proxyItem);
                if (key == null) {
                    continue;
                }
                ModelResourceLocation mrl = new ModelResourceLocation(key, "inventory");
                BakedModel existing = models.get(mrl);
                if (existing != null && !(existing instanceof BoundAlienHandBakedModel)) {
                    models.put(mrl, new BoundAlienHandBakedModel(existing));
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {
        private static final ThreadLocal<PlayerModel<AbstractClientPlayer>> SAVED_MODEL = ThreadLocal.withInitial(() -> null);
        private static final ThreadLocal<boolean[]> SAVED_LIMB_VISIBILITY = ThreadLocal.withInitial(() -> null);
        private static final ThreadLocal<boolean[]> PRE_HIDE_ARM_VISIBILITY = ThreadLocal.withInitial(() -> null);
        private static final ThreadLocal<Boolean> SUPPRESS_RENDER_ARM_OVERLAY = ThreadLocal.withInitial(() -> Boolean.FALSE);

        private ForgeBusEvents() {
        }

        public static boolean[] getPreHideArmVisibility() {
            return PRE_HIDE_ARM_VISIBILITY.get();
        }

        private static void restoreSavedModelVisibility() {
            PlayerModel<AbstractClientPlayer> prevModel = SAVED_MODEL.get();
            boolean[] saved = SAVED_LIMB_VISIBILITY.get();
            SAVED_MODEL.remove();
            SAVED_LIMB_VISIBILITY.remove();
            PRE_HIDE_ARM_VISIBILITY.remove();
            if (prevModel != null && saved != null) {
                prevModel.leftArm.visible = saved[0];
                prevModel.leftSleeve.visible = saved[1];
                prevModel.rightArm.visible = saved[2];
                prevModel.rightSleeve.visible = saved[3];
                prevModel.leftLeg.visible = saved[4];
                prevModel.leftPants.visible = saved[5];
                prevModel.rightLeg.visible = saved[6];
                prevModel.rightPants.visible = saved[7];
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
            // If a previous player's Pre was canceled by another mod after we hid limbs, restore the singleton model first
            restoreSavedModelVisibility();
            if (event.isCanceled()) {
                return;
            }
            if (!(event.getEntity() instanceof AbstractClientPlayer player) || player.isInvisible()) {
                return;
            }
            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            boolean[] saved = new boolean[]{
                    model.leftArm.visible, model.leftSleeve.visible,
                    model.rightArm.visible, model.rightSleeve.visible,
                    model.leftLeg.visible, model.leftPants.visible,
                    model.rightLeg.visible, model.rightPants.visible
            };
            SAVED_MODEL.set(model);
            SAVED_LIMB_VISIBILITY.set(saved);
            PRE_HIDE_ARM_VISIBILITY.set(new boolean[]{model.leftArm.visible, model.rightArm.visible});

            BodyModificationProvider.get(player).ifPresent(cap -> {
                if (shouldHideNativeLimb(cap, ProstheticSlot.LEFT_ARM)) {
                    model.leftArm.visible = false;
                    model.leftSleeve.visible = false;
                }
                if (shouldHideNativeLimb(cap, ProstheticSlot.RIGHT_ARM)) {
                    model.rightArm.visible = false;
                    model.rightSleeve.visible = false;
                }
                if (shouldHideNativeLimb(cap, ProstheticSlot.LEFT_LEG)) {
                    model.leftLeg.visible = false;
                    model.leftPants.visible = false;
                }
                if (shouldHideNativeLimb(cap, ProstheticSlot.RIGHT_LEG)) {
                    model.rightLeg.visible = false;
                    model.rightPants.visible = false;
                }
            });
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
            restoreSavedModelVisibility();
        }

        @SubscribeEvent
        public static void onRenderArm(RenderArmEvent event) {
            AbstractClientPlayer player = event.getPlayer();
            if (player == null || TaczCompat.isHoldingGun(player)) {
                return;
            }
            HumanoidArm arm = event.getArm();
            ProstheticSlot armSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            ProstheticSlot handSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            boolean hideNative = BodyModificationProvider.get(player)
                    .map(cap -> shouldHideNativeLimb(cap, armSlot) || cap.getLimbState(handSlot).isAmputated())
                    .orElse(false);
            if (hideNative) {
                event.setCanceled(true);
            }
            if (!Boolean.TRUE.equals(SUPPRESS_RENDER_ARM_OVERLAY.get())
                    && BodyModRenderLayer.hasFirstPersonOverlay(player, arm)) {
                BodyModRenderLayer.renderFirstPersonArm(
                        event.getPoseStack(),
                        event.getMultiBufferSource(),
                        event.getPackedLight(),
                        player,
                        arm
                );
            }
        }

        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            AbstractClientPlayer player = Minecraft.getInstance().player;
            if (player == null || TaczCompat.isHoldingGun(player)) {
                return;
            }
            if (!(event.getItemStack().getItem() instanceof BoundAlienHandItem)) {
                return;
            }
            HumanoidArm mainArm = player.getMainArm();
            HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
            if (!BodyModRenderLayer.hasFirstPersonProstheticOrAmputation(player, arm)) {
                return;
            }
            event.setCanceled(true);

            PoseStack poseStack = event.getPoseStack();
            float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
            float swing = event.getSwingProgress();
            float f1 = Mth.sqrt(swing);
            float f2 = -0.3F * Mth.sin(f1 * (float) Math.PI);
            float f3 = 0.4F * Mth.sin(f1 * ((float) Math.PI * 2.0F));
            float f4 = -0.4F * Mth.sin(swing * (float) Math.PI);

            poseStack.pushPose();
            poseStack.translate(f * (f2 + 0.64000005F), f3 - 0.6F - event.getEquipProgress() * 0.6F, f4 - 0.71999997F);
            poseStack.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
            float f5 = Mth.sin(swing * swing * (float) Math.PI);
            float f6 = Mth.sin(f1 * (float) Math.PI);
            poseStack.mulPose(Axis.YP.rotationDegrees(f * f6 * 70.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(f * f5 * -20.0F));

            // 挖掘时让第一人称工具手保持稳态前探姿势，抖动仅由手部 GeckoLib 动画驱动（上臂与躯干不抖动）
            Minecraft mc = Minecraft.getInstance();
            if (ToolHandClientHelper.isMiningWithOffhandTool(player)) {
                poseStack.translate(f * -0.22F, 0.16F, -0.24F);
                poseStack.mulPose(Axis.XP.rotationDegrees(-12.0F));
            }

            // 与原版 ItemInHandRenderer.renderPlayerArm 完全一致的 Y-down 手臂空间变换
            poseStack.translate(f * -1.0F, 3.6F, 3.5F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
            poseStack.translate(f * 5.6F, 0.0F, 0.0F);

            // 锯切原木时绕前臂纵轴滚转校正，抵消原版 renderPlayerArm 的侧倾，使第一人称圆锯呈水平横切姿态
            if (ToolHandClientHelper.getLocalMiningAnimCode(player) == 2) {
                float armAxisX = -f * (5.0F / 16.0F);
                poseStack.translate(armAxisX, 0.0F, 0.0F);
                poseStack.mulPose(Axis.YP.rotationDegrees(-f * 105.0F));
                poseStack.translate(-armAxisX, 0.0F, 0.0F);
            }

            ProstheticSlot armSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            ProstheticSlot handSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            boolean hideNativeArm = BodyModificationProvider.get(player)
                    .map(cap -> shouldHideNativeLimb(cap, armSlot) || cap.getLimbState(handSlot).isAmputated())
                    .orElse(false);
            if (!hideNativeArm && mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer playerRenderer) {
                SUPPRESS_RENDER_ARM_OVERLAY.set(Boolean.TRUE);
                try {
                    if (arm == HumanoidArm.RIGHT) {
                        playerRenderer.renderRightHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
                    } else {
                        playerRenderer.renderLeftHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
                    }
                } finally {
                    SUPPRESS_RENDER_ARM_OVERLAY.remove();
                }
            }
            // Always render prosthetic arm/hand and forearm organ overlays on top of optional native arm
            BodyModRenderLayer.renderFirstPersonArm(
                    poseStack,
                    event.getMultiBufferSource(),
                    event.getPackedLight(),
                    player,
                    arm
            );
            poseStack.popPose();
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                for (Player p : mc.level.players()) {
                    if (p instanceof AbstractClientPlayer clientPlayer) {
                        BodyModificationProvider.get(clientPlayer).ifPresent(cap -> cap.decrementToolHandAnimTicksSilent());
                        PlayerAnimBridge.updatePlayerAnim(clientPlayer);
                    }
                }
                if ((mc.level.getGameTime() & 63L) == 0L) {
                    PlayerAnimBridge.pruneInactive(mc.level.players());
                }
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            restoreSavedModelVisibility();
            PlayerAnimBridge.clearCache();
            ProceduralMechAnimator.clearCache();
        }

        private static boolean shouldHideNativeLimb(com.lsobodymod.api.IBodyModificationCapability cap, ProstheticSlot slot) {
            if (cap == null || slot == null) {
                return false;
            }
            LimbState state = cap.getLimbState(slot);
            if (state == null) {
                return false;
            }
            if (state.isAmputated()) {
                return true;
            }
            if (cap.isSlotVanityHidden(slot)) {
                return false;
            }
            return state.getTrackType() != LimbTrackType.NATIVE_FLESH
                    && BodyModRenderLayer.hasResolvedGeoModel(state.getProstheticStack());
        }
    }
}
