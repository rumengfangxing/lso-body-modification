package com.lsobodymod.mixin;

import com.lsobodymod.logic.LimbMobilityHandler;
import com.lsobodymod.logic.SprintBLimbOrganHandler;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forces {@link Pose#SWIMMING} (crawling) when both legs are non-functional,
 * and disables fluid current pushing when {@code anchored_heavy_foot} is equipped.
 */
@Mixin(Player.class)
public class PlayerPoseMixin {

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$forceCrawlPose(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (LimbMobilityHandler.mustCrawl(self)) {
            self.setForcedPose(Pose.SWIMMING);
            self.setPose(Pose.SWIMMING);
            self.getPersistentData().putBoolean(LimbMobilityHandler.TAG_FORCED_CRAWL, true);
            ci.cancel();
        } else if (self.getPersistentData().getBoolean(LimbMobilityHandler.TAG_FORCED_CRAWL)) {
            self.setForcedPose(null);
            self.getPersistentData().remove(LimbMobilityHandler.TAG_FORCED_CRAWL);
        }
    }

    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$blockFluidPushWithAnchoredFoot(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        if (SprintBLimbOrganHandler.hasFunctionalAnchoredFoot(self)) {
            cir.setReturnValue(false);
        }
    }
}
