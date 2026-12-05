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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import java.util.UUID;

/**
 * Heavy alien hand weapon ({@code HAND} 异形手):
 * <ul>
 *     <li>Left-click melee: armor-shredding straight punch scaling strongly with surplus stress ({@code R_stress})</li>
 *     <li>Right-click hold &amp; release: pressurized armor-piercing bunker punch with heavy knockback</li>
 * </ul>
 */
public class PileBunkerFistItem extends Item implements IScaledMechProsthetic, IAlienHandWeapon {
    private static final UUID ARMOR_SHRED_UUID = UUID.fromString("c3d4e5f6-3333-4000-8000-000000000001");
    private static final int MAX_USE_DURATION = 72000;

    public PileBunkerFistItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 250.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.55f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.40f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (2.5f + 1.2f * mechCoreEff) * (1.0f + 0.25f * rStress);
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
        if (!level.isClientSide() && living instanceof ServerPlayer player) {
            int used = MAX_USE_DURATION - remainingUseDuration;
            if (used == 10 || used == 24) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.45f, used >= 24 ? 1.45f : 1.0f);
                player.serverLevel().sendParticles(ParticleTypes.CLOUD,
                        player.getX(), player.getY() + 1.1, player.getZ(),
                        4, 0.2, 0.2, 0.2, 0.04);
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
        if (used < 6) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean paid = false;
        if (cap.getAirBuffer() >= 4.0f) {
            paid = PowerAndCoreLogic.consumeAirShield(cap, 4.0f) > 0.0f;
        } else if (PowerAndCoreLogic.consumePower(cap, handSlot, 6.0f)) {
            paid = true;
        } else if (PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f) {
            player.causeFoodExhaustion(0.5f);
            paid = true;
        }
        if (!paid) {
            return;
        }

        float chargeRatio = Math.min(1.0f, used / 24.0f);
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float rStress = GrowthFormulaHelper.getSurplusStressFactor(availSU, upkeepSU);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

        float bunkerDmg = GrowthFormulaHelper.computeEffectiveDamage(
                (6.0f + 9.0f * chargeRatio) * conduction, 0.55f, 0.95f, cap, player, availSU, upkeepSU);
        float knock = (1.3f + 1.2f * chargeRatio) * conduction;

        ServerLevel serverLevel = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = 4.2;

        Vec3 impactPos = eye.add(look.scale(2.6));
        serverLevel.sendParticles(ParticleTypes.EXPLOSION, impactPos.x, impactPos.y, impactPos.z, 2, 0.25, 0.25, 0.25, 0.0);
        serverLevel.sendParticles(ParticleTypes.CRIT, impactPos.x, impactPos.y, impactPos.z, 18, 0.5, 0.4, 0.5, 0.2);

        AABB search = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive() && !player.isAlliedTo(e));
        for (LivingEntity target : targets) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye);
            double dist = toTarget.length();
            if (dist > range + 0.8 || dist < 0.01) {
                continue;
            }
            if (toTarget.normalize().dot(look) < 0.55) {
                continue;
            }
            applyArmorShred(target, -(5.0 + 4.0 * rStress + 3.0 * chargeRatio));
            target.hurt(player.damageSources().playerAttack(player), bunkerDmg);
            // Extra armor-piercing kinetic shock component
            if (target.isAlive() && target.getArmorValue() > 0) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().sonicBoom(player), bunkerDmg * 0.35f);
            }
            target.setDeltaMovement(target.getDeltaMovement().add(look.x * knock, 0.38, look.z * knock));
            target.hurtMarked = true;
        }

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.65f, 1.25f);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 0.85f);
        player.getCooldowns().addCooldown(boundStack.getItem(), 40);
        PlayerLimbsMenu.syncCapability(player, cap);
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
        PowerAndCoreLogic.consumePower(cap, handSlot, 2.0f);

        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float rStress = GrowthFormulaHelper.getSurplusStressFactor(availSU, upkeepSU);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

        float straightDmg = GrowthFormulaHelper.computeEffectiveDamage(
                3.5f * conduction, 0.45f, 0.85f, cap, player, availSU, upkeepSU);
        event.setAmount(event.getAmount() + straightDmg);
        applyArmorShred(target, -(4.0 + 3.0 * rStress));

        player.serverLevel().sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                10, 0.3, 0.3, 0.3, 0.15);
        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.45f, 0.85f);
    }

    private static void applyArmorShred(LivingEntity target, double delta) {
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor == null) {
            return;
        }
        if (armor.getModifier(ARMOR_SHRED_UUID) != null) {
            armor.removeModifier(ARMOR_SHRED_UUID);
        }
        armor.addTransientModifier(new AttributeModifier(
                ARMOR_SHRED_UUID, "lsobodymod.pile_bunker_armor_shred", delta, AttributeModifier.Operation.ADDITION
        ));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.pile_bunker_fist").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(getBaseDurability(stack)),
                String.format("%.2f", getKMod(stack)),
                String.format("%.2f", getKHp(stack))
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
