package com.lsobodymod.mixin;

import com.lsobodymod.client.render.BodyModRenderLayer;
import com.lsobodymod.client.render.ClientRenderEvents;
import com.lsobodymod.compat.playeranim.PlayerAnimBridge;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bridges upper-body prosthetic rendering into PlayerAnimator's
 * {@code FirstPersonMode.THIRD_PERSON_MODEL} pass (used by BetterCombat first-person swings),
 * where PlayerAnimator filters out all {@link RenderLayer}s except {@link PlayerItemInHandLayer}.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerFirstPersonMixin {

    @SuppressWarnings("unchecked")
    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("RETURN")
    )
    private void lsobodymod$renderProstheticsInPlayerAnimFirstPerson(PoseStack poseStack,
                                                                     MultiBufferSource bufferSource,
                                                                     int packedLight,
                                                                     LivingEntity livingEntity,
                                                                     float limbSwing,
                                                                     float limbSwingAmount,
                                                                     float partialTick,
                                                                     float ageInTicks,
                                                                     float netHeadYaw,
                                                                     float headPitch,
                                                                     CallbackInfo ci) {
        if (!(((Object) this) instanceof PlayerItemInHandLayer<?, ?>)) {
            return;
        }
        if (!(livingEntity instanceof AbstractClientPlayer player) || player.isInvisible()) {
            return;
        }
        if (!PlayerAnimBridge.isFirstPersonPass()) {
            return;
        }
        EntityModel<?> parentModel = ((RenderLayer<?, ?>) (Object) this).getParentModel();
        if (!(parentModel instanceof PlayerModel<?> rawPlayerModel)) {
            return;
        }
        boolean[] preHide = ClientRenderEvents.ForgeBusEvents.getPreHideArmVisibility();
        boolean showLeft = (preHide != null ? preHide[0] : PlayerAnimBridge.shouldShowArmInFirstPersonPass(player, HumanoidArm.LEFT))
                || BodyModRenderLayer.hasFirstPersonOverlay(player, HumanoidArm.LEFT);
        boolean showRight = (preHide != null ? preHide[1] : PlayerAnimBridge.shouldShowArmInFirstPersonPass(player, HumanoidArm.RIGHT))
                || BodyModRenderLayer.hasFirstPersonOverlay(player, HumanoidArm.RIGHT);
        BodyModRenderLayer.renderFirstPersonPassUpperBody(
                poseStack,
                bufferSource,
                packedLight,
                player,
                (PlayerModel<AbstractClientPlayer>) rawPlayerModel,
                ageInTicks,
                showLeft,
                showRight
        );
    }
}
