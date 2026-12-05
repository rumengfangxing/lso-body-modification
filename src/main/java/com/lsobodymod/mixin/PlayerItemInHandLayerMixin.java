package com.lsobodymod.mixin;

import com.lsobodymod.item.BoundAlienHandItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses rendering {@link BoundAlienHandItem} as a flat 2D handheld sprite in third-person
 * {@link PlayerItemInHandLayer}, since the equipped alien hand prosthetic is rendered in 3D
 * by {@code BodyModRenderLayer}.
 */
@Mixin(PlayerItemInHandLayer.class)
public abstract class PlayerItemInHandLayerMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$hideBoundAlienHandSprite(LivingEntity entity,
                                                     ItemStack stack,
                                                     ItemDisplayContext displayContext,
                                                     HumanoidArm arm,
                                                     PoseStack poseStack,
                                                     MultiBufferSource buffer,
                                                     int packedLight,
                                                     CallbackInfo ci) {
        if (BoundAlienHandItem.isBoundAlienHand(stack)) {
            ci.cancel();
        }
    }
}
