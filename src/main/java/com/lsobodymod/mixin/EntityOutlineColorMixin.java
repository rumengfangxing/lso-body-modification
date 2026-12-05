package com.lsobodymod.mixin;

import com.lsobodymod.client.TacticalVisorClientHelper;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only mixin assigning Friend-or-Foe outline colors (hostile red, ally cyan-green, neutral amber)
 * when {@code tactical_scanner_visor} highlights an entity without an explicit scoreboard team.
 */
@Mixin(Entity.class)
public class EntityOutlineColorMixin {

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$tacticalVisorColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level().isClientSide() && self.getTeam() == null) {
            int color = TacticalVisorClientHelper.getHighlightColor(self);
            if (color >= 0) {
                cir.setReturnValue(color);
            }
        }
    }
}
