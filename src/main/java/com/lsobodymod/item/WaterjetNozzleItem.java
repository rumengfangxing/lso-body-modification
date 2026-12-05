package com.lsobodymod.item;

import com.lsobodymod.api.IBodyModSkillProvider;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.FuelHelper;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * {@code FOREARM} mechanical organ reading the implanted {@code copper_fluid_sac}:
 * <ul>
 *     <li>Melee procs: injects harmful potion fluids, scorches with lava/fuel, or slices with water</li>
 *     <li>Active skill ({@code active_trigger}): fires a 6-block directional high-pressure fluid beam</li>
 * </ul>
 */
public class WaterjetNozzleItem extends Item implements IBodyModSkillProvider {
    public WaterjetNozzleItem(Properties properties) {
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
        FluidStack fluid = FluidSacHandler.getImplantedFluid(cap);
        if (fluid.isEmpty() || fluid.getAmount() < 100) {
            return 0;
        }

        boolean isCombustible = FuelHelper.isCombustibleFluid(fluid);
        boolean isPotion = FluidSacHandler.isPotionFluid(fluid);
        boolean isWater = FluidSacHandler.isPlainWater(fluid);
        if (!isCombustible && !isPotion && !isWater) {
            return 0;
        }

        FluidStack drained = FluidSacHandler.drainImplanted(cap, 100, true);
        if (drained.isEmpty()) {
            return 0;
        }

        ServerLevel level = player.serverLevel();
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, interfaceSlot.parentArmSlot()));
        float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
        float range = GrowthFormulaHelper.computeScaledEffect(6.0f, 0.25f, 0.20f, cap, availSU, upkeepSU);

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        // Spawn beam particles along forward ray
        for (int step = 1; step <= Math.round(range * 2); step++) {
            double d = step * 0.5;
            Vec3 p = eye.add(look.scale(d));
            if (isCombustible) {
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 3, 0.15, 0.15, 0.15, 0.04);
                if (step % 2 == 0) {
                    level.sendParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.02);
                }
            } else if (isPotion) {
                level.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 4, 0.2, 0.2, 0.2, 0.05);
            } else {
                level.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 5, 0.15, 0.15, 0.15, 0.08);
                level.sendParticles(ParticleTypes.CLOUD, p.x, p.y, p.z, 1, 0.08, 0.08, 0.08, 0.02);
                BlockPos bp = BlockPos.containing(p);
                if (level.getBlockState(bp).is(Blocks.FIRE)) {
                    level.removeBlock(bp, false);
                }
            }
        }

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.8);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> e != player && e.isAlive());

        for (LivingEntity target : candidates) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye);
            double dist = toTarget.length();
            if (dist > range + 0.8 || dist < 0.01) {
                continue;
            }
            if (toTarget.normalize().dot(look) < 0.65) {
                continue;
            }
            boolean isAlly = player.isAlliedTo(target);

            if (isCombustible && !isAlly) {
                float dmg = GrowthFormulaHelper.computeEffectiveDamage(
                        5.5f * conduction, 0.50f, 0.55f, cap, player, availSU, upkeepSU);
                target.hurt(player.damageSources().inFire(), dmg);
                target.setSecondsOnFire(6);
            } else if (isPotion) {
                List<MobEffectInstance> effects = PotionUtils.getAllEffects(drained.getTag());
                float durScale = (1.0f + 0.30f * gMod) * conduction;
                for (MobEffectInstance eff : effects) {
                    boolean beneficial = eff.getEffect().isBeneficial();
                    if ((beneficial && isAlly) || (!beneficial && !isAlly)) {
                        if (eff.getEffect().isInstantenous()) {
                            eff.getEffect().applyInstantenousEffect(player, player, target, eff.getAmplifier(), 1.0);
                        } else {
                            int dur = Math.max(20, Math.round(eff.getDuration() * durScale));
                            target.addEffect(new MobEffectInstance(
                                    eff.getEffect(), dur, eff.getAmplifier(),
                                    eff.isAmbient(), eff.isVisible(), eff.showIcon()));
                        }
                    }
                }
            } else if (isWater && !isAlly) {
                float baseDmg = 4.0f * conduction;
                if (target instanceof Blaze || target instanceof MagmaCube || target instanceof EnderMan) {
                    baseDmg *= 2.2f;
                }
                float dmg = GrowthFormulaHelper.computeEffectiveDamage(
                        baseDmg, 0.40f, 0.50f, cap, player, availSU, upkeepSU);
                target.hurt(player.damageSources().playerAttack(player), dmg);
                target.clearFire();
                target.setDeltaMovement(target.getDeltaMovement().add(look.scale(0.85 * conduction).add(0.0, 0.25, 0.0)));
                target.hurtMarked = true;
            }
        }

        if (isCombustible) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 1.0f);
        } else if (isPotion) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.7f, 1.1f);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.85f, 1.35f);
        }

        cap.markDirty();
        return 60;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.waterjet_nozzle").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
