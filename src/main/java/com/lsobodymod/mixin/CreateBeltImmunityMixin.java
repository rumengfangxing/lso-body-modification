package com.lsobodymod.mixin;

import com.lsobodymod.logic.SprintBLimbOrganHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional soft-compatibility mixin granting Create Mechanical Belt push immunity
 * when {@code anchored_heavy_foot} is equipped. Silently skipped if Create is not loaded.
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.kinetics.belt.transport.BeltMovementHandler", remap = false)
public class CreateBeltImmunityMixin {

    @Inject(method = "canBeTransported(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void lsobodymod$blockBeltPushWithAnchoredFoot(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player player && SprintBLimbOrganHandler.hasFunctionalAnchoredFoot(player)) {
            cir.setReturnValue(false);
        }
    }
}
