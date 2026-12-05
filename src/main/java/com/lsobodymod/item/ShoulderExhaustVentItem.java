package com.lsobodymod.item;

import com.lsobodymod.api.IBodyModSkillProvider;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * {@code SHOULDER} mechanical organ: passively bleeds excess thermal load to prevent overheating,
 * and on {@code active_trigger} instantaneously vents stored heat into a scalding steam smokescreen
 * knocking back and blinding nearby enemies.
 */
public class ShoulderExhaustVentItem extends Item implements IBodyModSkillProvider {
    public ShoulderExhaustVentItem(Properties properties) {
        super(properties);
    }

    @Override
    public int triggerActiveSkill(ServerPlayer player,
                                  IBodyModificationCapability cap,
                                  ItemStack stack,
                                  @Nullable ProstheticSlot limbSlot,
                                  @Nullable InterfaceSlot interfaceSlot) {
        if (player == null || cap == null || interfaceSlot == null) {
            return 0;
        }
        int currentHeat = cap.getFuelBurnTicks();
        boolean paid = currentHeat >= 20;
        if (!paid) {
            paid = PowerAndCoreLogic.consumePower(cap, interfaceSlot.parentArmSlot(), 8.0f);
        }
        if (!paid) {
            return 0;
        }

        cap.setFuelBurnTicks(0);
        player.clearFire();

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = PowerAndCoreLogic.getArmConductionMultiplier(cap, interfaceSlot.parentArmSlot());
        float heatRatio = Math.min(1.0f, currentHeat / 300.0f);

        float radius = GrowthFormulaHelper.computeScaledEffect(4.5f, 0.25f, 0.20f, cap, availSU, upkeepSU);
        float knockStrength = GrowthFormulaHelper.computeScaledEffect(
                (1.0f + 0.75f * heatRatio) * Math.max(0.75f, conduction), 0.25f, 0.30f, cap, availSU, upkeepSU
        );
        float scaldDamage = currentHeat >= 80
                ? GrowthFormulaHelper.computeEffectiveDamage(
                (2.5f + 4.5f * heatRatio) * Math.max(0.75f, conduction), 0.35f, 0.45f, cap, player, availSU, upkeepSU)
                : 0.0f;

        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                player.getX(), player.getY() + 1.1, player.getZ(),
                26, 1.4, 0.6, 1.4, 0.05);
        level.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 1.0, player.getZ(),
                22, 1.6, 0.5, 1.6, 0.12);

        AABB area = player.getBoundingBox().inflate(radius, 2.5, radius);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive() && !player.isAlliedTo(e));
        for (LivingEntity target : targets) {
            Vec3 away = target.position().subtract(player.position());
            double dist = Math.max(0.2, away.horizontalDistance());
            Vec3 push = new Vec3(away.x / dist * knockStrength, 0.38, away.z / dist * knockStrength);
            target.setDeltaMovement(target.getDeltaMovement().add(push));
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
            if (scaldDamage > 0.0f) {
                target.hurt(player.damageSources().inFire(), scaldDamage);
                target.setSecondsOnFire(3);
            }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.PLAYERS, 0.9f, 0.85f);
        cap.markDirty();
        return 120;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.shoulder_exhaust_vent").withStyle(ChatFormatting.GOLD));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
