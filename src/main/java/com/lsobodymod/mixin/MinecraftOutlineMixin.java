package com.lsobodymod.mixin;

import com.lsobodymod.client.TacticalVisorClientHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only mixin enabling entity silhouette outlines for {@code tactical_scanner_visor}.
 */
@Mixin(Minecraft.class)
public class MinecraftOutlineMixin {

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$tacticalVisorGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TacticalVisorClientHelper.shouldHighlight(entity)) {
            cir.setReturnValue(true);
        }
    }
}
