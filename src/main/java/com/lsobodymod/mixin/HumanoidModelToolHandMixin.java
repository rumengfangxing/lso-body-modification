package com.lsobodymod.mixin;

import com.lsobodymod.client.ToolHandClientHelper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents vanilla {@link HumanoidModel#setupAttackAnimation} from twisting/shaking
 * the player's torso ({@code body.yRot}) and arms while an offhand mechanical tool hand
 * is actively mining or processing, while preserving crouch/walk/swim torso poses.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelToolHandMixin<T extends LivingEntity> {

    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$suppressTorsoShakeOnToolHand(T entity, float ageInTicks, CallbackInfo ci) {
        if (entity instanceof Player player && ToolHandClientHelper.shouldSuppressTorsoAttackAnim(player)) {
            ci.cancel();
        }
    }
}
