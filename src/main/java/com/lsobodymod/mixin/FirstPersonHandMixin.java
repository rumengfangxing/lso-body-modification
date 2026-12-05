package com.lsobodymod.mixin;

import com.lsobodymod.client.ToolHandClientHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Locks the first-person main hand steady (swingProgress = 0, calm resting height) while
 * the player mines blocks using an active offhand mechanical tool hand.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class FirstPersonHandMixin {

    @ModifyVariable(
            method = "renderArmWithItem",
            at = @At("HEAD"),
            ordinal = 2,
            argsOnly = true
    )
    private float lsobodymod$lockMainHandSwing(float swingProgress,
                                               AbstractClientPlayer player,
                                               float partialTicks,
                                               float interpolatedPitch,
                                               InteractionHand hand,
                                               float ignoredSwing,
                                               ItemStack stack,
                                               float equipProgress,
                                               PoseStack poseStack,
                                               MultiBufferSource buffer,
                                               int combinedLight) {
        if (hand == InteractionHand.MAIN_HAND && ToolHandClientHelper.shouldLockMainHandFirstPerson(player)) {
            return 0.0F;
        }
        return swingProgress;
    }

    @ModifyVariable(
            method = "renderArmWithItem",
            at = @At("HEAD"),
            ordinal = 3,
            argsOnly = true
    )
    private float lsobodymod$steadyMainHandEquip(float equipProgress,
                                                 AbstractClientPlayer player,
                                                 float partialTicks,
                                                 float interpolatedPitch,
                                                 InteractionHand hand,
                                                 float swingProgress,
                                                 ItemStack stack,
                                                 float ignoredEquip,
                                                 PoseStack poseStack,
                                                 MultiBufferSource buffer,
                                                 int combinedLight) {
        if (hand == InteractionHand.MAIN_HAND && ToolHandClientHelper.shouldLockMainHandFirstPerson(player)) {
            return Math.max(equipProgress, 0.20F);
        }
        return equipProgress;
    }
}
