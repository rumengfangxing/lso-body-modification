package com.lsobodymod.item;

import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.menu.PlayerLimbsMenu;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Endgame FE alien hand weapon ({@code HAND} 异形手):
 * <ul>
 *     <li>Left-click melee: chain-lightning arc bouncing up to 3 nearby enemies with paralysis</li>
 *     <li>Right-click charge &amp; release: 12-block piercing linear electromagnetic punch with heavy paralysis</li>
 * </ul>
 */
public class RailgunArcClawItem extends Item implements IScaledMechProsthetic, IAlienHandWeapon {
    private static final int MAX_USE_DURATION = 72000;
    private static final int MELEE_FE_COST = 25;
    private static final int RAILGUN_FE_COST = 80;

    public RailgunArcClawItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 290.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.60f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.40f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (3.0f + 1.5f * mechCoreEff) * (1.0f + 0.25f * rStress);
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
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> onAlienRightClick(Level level,
                                                                Player player,
                                                                InteractionHand hand,
                                                                ItemStack boundStack,
                                                                ProstheticSlot handSlot,
                                                                ItemStack prostheticStack) {
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || cap.getFeBuffer() < RAILGUN_FE_COST) {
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
        if (!level.isClientSide() && living instanceof ServerPlayer player) {
            int used = MAX_USE_DURATION - remainingUseDuration;
            if (used == 8 || used == 20) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.55f, used >= 20 ? 1.85f : 1.3f);
                player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        player.getX(), player.getY() + 1.1, player.getZ(),
                        6, 0.25, 0.25, 0.25, 0.1);
            }
        }
    }

    @Override
    public void onAlienReleaseUsing(ItemStack boundStack,
                                    Level level,
                                    LivingEntity living,
                                    ProstheticSlot handSlot,
                                    ItemStack prostheticStack,
                                    int timeLeft) {
        if (level.isClientSide() || !(living instanceof ServerPlayer player)) {
            return;
        }
        int used = MAX_USE_DURATION - timeLeft;
        if (used < 8) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || cap.getFeBuffer() < RAILGUN_FE_COST) {
            return;
        }

        cap.setFeBuffer(cap.getFeBuffer() - RAILGUN_FE_COST);

        float chargeRatio = Math.min(1.0f, used / 24.0f);
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.8f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

        double range = GrowthFormulaHelper.computeScaledEffect(12.0f, 0.25f, 0.20f, cap, availSU, upkeepSU);
        float beamDmg = GrowthFormulaHelper.computeEffectiveDamage(
                (8.0f + 10.0f * chargeRatio) * conduction, 0.60f, 0.75f, cap, player, availSU, upkeepSU);

        ServerLevel serverLevel = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        for (int step = 1; step <= Math.round(range); step++) {
            Vec3 p = eye.add(look.scale(step));
            if (step % 2 == 0) {
                serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 5, 0.2, 0.2, 0.2, 0.12);
        }

        AABB search = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.6);
        List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive() && !player.isAlliedTo(e));

        for (LivingEntity target : candidates) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye);
            double proj = toTarget.dot(look);
            if (proj < 0.0 || proj > range + 0.8) {
                continue;
            }
            Vec3 closest = eye.add(look.scale(proj));
            if (closest.distanceToSqr(target.getBoundingBox().getCenter()) > 2.25) {
                continue;
            }
            target.hurt(player.damageSources().sonicBoom(player), beamDmg);
            // Electromagnetic paralysis
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 4, false, true, true));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, false, true, true));
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 1, false, true, true));
            target.setDeltaMovement(target.getDeltaMovement().add(look.scale(0.85 * conduction).add(0.0, 0.25, 0.0)));
            target.hurtMarked = true;
        }

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.55f, 1.45f);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.45f, 1.6f);
        player.getCooldowns().addCooldown(boundStack.getItem(), 45);
        PlayerLimbsMenu.syncCapability(player, cap);
    }

    @Override
    public void onAlienMeleeHit(ServerPlayer player,
                                LivingEntity target,
                                IBodyModificationCapability cap,
                                ProstheticSlot handSlot,
                                ItemStack prostheticStack,
                                LivingHurtEvent event) {
        if (cap.getFeBuffer() < MELEE_FE_COST) {
            return;
        }
        cap.setFeBuffer(cap.getFeBuffer() - MELEE_FE_COST);

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.8f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

        float arcDmg = GrowthFormulaHelper.computeEffectiveDamage(
                3.5f * conduction, 0.50f, 0.65f, cap, player, availSU, upkeepSU);
        event.setAmount(event.getAmount() + arcDmg);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, true, true));

        // Chain lightning bounce up to 3 nearby targets within 5 blocks
        ServerLevel level = player.serverLevel();
        Set<UUID> visited = new HashSet<>();
        visited.add(player.getUUID());
        visited.add(target.getUUID());

        LivingEntity current = target;
        float hopDmg = arcDmg * 0.75f;
        for (int hop = 0; hop < 3; hop++) {
            AABB search = current.getBoundingBox().inflate(5.0, 3.0, 5.0);
            List<LivingEntity> nextCandidates = level.getEntitiesOfClass(LivingEntity.class, search,
                    e -> e.isAlive() && !visited.contains(e.getUUID()) && !player.isAlliedTo(e));
            if (nextCandidates.isEmpty()) {
                break;
            }
            LivingEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (LivingEntity c : nextCandidates) {
                double d = c.distanceToSqr(current);
                if (d < bestDist) {
                    bestDist = d;
                    best = c;
                }
            }
            if (best == null) {
                break;
            }
            visited.add(best.getUUID());
            spawnSparkLine(level, current.getBoundingBox().getCenter(), best.getBoundingBox().getCenter());
            best.hurt(player.damageSources().magic(), hopDmg);
            best.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, true, true));
            current = best;
            hopDmg *= 0.75f;
        }

        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                10, 0.35, 0.35, 0.35, 0.15);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.35f, 1.8f);
        PlayerLimbsMenu.syncCapability(player, cap);
    }

    private static void spawnSparkLine(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 diff = to.subtract(from);
        int steps = Math.max(4, (int) Math.ceil(diff.length() * 3.0));
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            Vec3 p = from.add(diff.scale(t));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.02);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.railgun_arc_claw").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(getBaseDurability(stack)),
                String.format("%.2f", getKMod(stack)),
                String.format("%.2f", getKHp(stack))
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
