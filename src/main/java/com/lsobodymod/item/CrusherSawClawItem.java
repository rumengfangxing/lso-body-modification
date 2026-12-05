package com.lsobodymod.item;

import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.UpperLimbWeaponHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Heavy alien hand weapon ({@code HAND} 异形手):
 * <ul>
 *     <li>Left-click melee: high-frequency tearing slashes inflicting stacking mechanical bleed DOT</li>
 *     <li>Right-click hold channel: point-blank continuous multi-hit shred &amp; pin</li>
 * </ul>
 */
public class CrusherSawClawItem extends Item implements IScaledMechProsthetic, IAlienHandWeapon {
    private static final int MAX_USE_DURATION = 72000;

    public CrusherSawClawItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 220.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.50f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.35f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (2.0f + 1.0f * mechCoreEff) * (1.0f + 0.20f * rStress);
    }

    @Override
    public float getAttackSpeedBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return 0.15f * (1.0f + 0.35f * rStress);
    }

    @Override
    public int getAlienUseDuration(ItemStack prostheticStack) {
        return MAX_USE_DURATION;
    }

    @Override
    public UseAnim getAlienUseAnim(ItemStack prostheticStack) {
        return UseAnim.SPEAR;
    }

    @Override
    public InteractionResultHolder<ItemStack> onAlienRightClick(Level level,
                                                                Player player,
                                                                InteractionHand hand,
                                                                ItemStack boundStack,
                                                                ProstheticSlot handSlot,
                                                                ItemStack prostheticStack) {
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || (!PowerAndCoreLogic.isLimbPowered(cap, handSlot) && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f)) {
            return InteractionResultHolder.pass(boundStack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(boundStack);
    }

    @Override
    public void onAlienUseTick(Level level,
                               LivingEntity living,
                               ItemStack boundStack,
                               ProstheticSlot handSlot,
                               ItemStack prostheticStack,
                               int remainingUseDuration) {
        if (level.isClientSide() || !(living instanceof ServerPlayer player)) {
            return;
        }
        int used = MAX_USE_DURATION - remainingUseDuration;
        if (used <= 0 || used % 5 != 0) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || (!PowerAndCoreLogic.isLimbPowered(cap, handSlot) && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f)) {
            player.stopUsingItem();
            return;
        }

        if (!PowerAndCoreLogic.consumePower(cap, handSlot, 1.2f) && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
            player.stopUsingItem();
            return;
        }

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));
        float shredDmg = GrowthFormulaHelper.computeEffectiveDamage(
                2.2f * conduction, 0.45f, 0.55f, cap, player, availSU, upkeepSU);
        float bleedDmg = GrowthFormulaHelper.computeEffectiveDamage(
                1.4f * conduction, 0.35f, 0.45f, cap, player, availSU, upkeepSU);

        ServerLevel serverLevel = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = 2.8;

        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.1);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !player.isAlliedTo(e));

        int hits = 0;
        for (LivingEntity target : targets) {
            if (hits >= 2) {
                break;
            }
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye);
            double dist = toTarget.length();
            if (dist > range + 0.7 || dist < 0.01 || toTarget.normalize().dot(look) < 0.55) {
                continue;
            }
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), shredDmg);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 18, 2, false, false, true));
            UpperLimbWeaponHandler.applyBleed(target, bleedDmg, 80);

            // Lightly pull target into saw teeth
            Vec3 pull = player.position().add(look.scale(1.2)).subtract(target.position()).scale(0.18);
            target.setDeltaMovement(target.getDeltaMovement().scale(0.4).add(pull.x, 0.02, pull.z));
            target.hurtMarked = true;

            serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK,
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    1, 0.15, 0.15, 0.15, 0.0);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.12);
            hits++;
        }

        serverLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, hits > 0 ? 0.55f : 0.3f, 1.55f);
    }

    @Override
    public void onAlienMeleeHit(ServerPlayer player,
                                LivingEntity target,
                                IBodyModificationCapability cap,
                                ProstheticSlot handSlot,
                                ItemStack prostheticStack,
                                LivingHurtEvent event) {
        if (!PowerAndCoreLogic.isLimbPowered(cap, handSlot) && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
            return;
        }
        PowerAndCoreLogic.consumePower(cap, handSlot, 1.5f);

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

        float tearDmg = GrowthFormulaHelper.computeEffectiveDamage(
                2.5f * conduction, 0.50f, 0.55f, cap, player, availSU, upkeepSU);
        float bleedDmg = GrowthFormulaHelper.computeEffectiveDamage(
                1.5f * conduction, 0.35f, 0.45f, cap, player, availSU, upkeepSU);
        event.setAmount(event.getAmount() + tearDmg);
        target.invulnerableTime = Math.min(target.invulnerableTime, 12);
        UpperLimbWeaponHandler.applyBleed(target, bleedDmg, 80);

        player.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                1, 0.2, 0.2, 0.2, 0.0);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.crusher_saw_claw").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(getBaseDurability(stack)),
                String.format("%.2f", getKMod(stack)),
                String.format("%.2f", getKHp(stack))
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
