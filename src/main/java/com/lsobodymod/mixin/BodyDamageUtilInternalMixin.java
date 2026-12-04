package com.lsobodymod.mixin;

import com.lsobodymod.logic.LimbVitalsHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;
import sfiomn.legendarysurvivaloverhaul.api.data.json.JsonHealingConsumable;
import sfiomn.legendarysurvivaloverhaul.api.data.manager.BodyDamageDataManager;
import sfiomn.legendarysurvivaloverhaul.util.internal.BodyDamageUtilInternal;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Intercepts LSO's {@link BodyDamageUtilInternal} damage and healing entry points to enforce
 * dual-track limb vitals and ★ star-mark absorption protection without neighbour overflow or re-entry.
 */
@Mixin(value = BodyDamageUtilInternal.class, remap = false)
public class BodyDamageUtilInternalMixin {

    @Unique
    private static final ThreadLocal<Deque<Float>> lsobodymod$preHealDamageStack =
            ThreadLocal.withInitial(ArrayDeque::new);

    @ModifyVariable(method = "hurtBodyPart", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float lsobodymod$modifyHurtDamage(float damageValue, Player player, BodyPartEnum bodyPartEnum) {
        float remaining = LimbVitalsHandler.onPreHurtBodyPart(player, bodyPartEnum, damageValue);
        return Math.max(0.0f, remaining);
    }

    @Inject(method = "applyConsumableHealing", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$onPreApplyConsumableHealing(Player player, ItemStack itemStack, boolean isFirstAid, CallbackInfo ci) {
        if (player == null || itemStack == null || itemStack.isEmpty()) {
            return;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(itemStack.getItem());
        if (key == null) {
            return;
        }
        JsonHealingConsumable consumable = BodyDamageDataManager.getHealingItem(key);
        if (consumable != null && consumable.healingCharges <= 0 && !LimbVitalsHandler.canConsumeWholeBodyHealing(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "healBodyPart", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$onPreHealBodyPart(Player player, BodyPartEnum bodyPartEnum, float healingValue, CallbackInfo ci) {
        if (!LimbVitalsHandler.canHealBodyPart(player, bodyPartEnum)) {
            ci.cancel();
            return;
        }
        Deque<Float> stack = lsobodymod$preHealDamageStack.get();
        if (stack.size() >= 4) {
            // Clear any stale entries left by an abnormal exception in a prior call.
            stack.clear();
        }
        float preDamage = (player != null && !player.level().isClientSide())
                ? LimbVitalsHandler.getBodyPartDamage(player, bodyPartEnum)
                : -1.0f;
        stack.push(preDamage);
    }

    @Inject(method = "healBodyPart", at = @At("RETURN"))
    private void lsobodymod$onPostHealBodyPart(Player player, BodyPartEnum bodyPartEnum, float healingValue, CallbackInfo ci) {
        Deque<Float> stack = lsobodymod$preHealDamageStack.get();
        if (stack.isEmpty()) {
            return;
        }
        float preDamage = stack.pop();
        if (preDamage < 0.0f || player == null || player.level().isClientSide()) {
            return;
        }
        float postDamage = LimbVitalsHandler.getBodyPartDamage(player, bodyPartEnum);
        if (postDamage >= 0.0f) {
            float actualHealed = Math.max(0.0f, preDamage - postDamage);
            if (actualHealed > 0.0f) {
                LimbVitalsHandler.onPostHealBodyPart(player, bodyPartEnum, actualHealed);
            }
        }
    }

    @Inject(method = "applyHealingTimeBodyPart", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$onPreApplyHealingTime(Player player, BodyPartEnum bodyPartEnum, float healingValue, int healingTime, CallbackInfo ci) {
        if (!LimbVitalsHandler.canHealBodyPart(player, bodyPartEnum)) {
            ci.cancel();
        }
    }
}
