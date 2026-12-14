package com.lsobodymod.item;

import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.logic.BioOrganHandler;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.UpperLimbWeaponHandler;
import com.lsobodymod.registry.ModAttributes;
import net.minecraft.ChatFormatting;
import com.lsobodymod.registry.ModParticles;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyDamageUtil;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Biological alien-hand weapon ({@code alien_claw_hand}, distinct from dexterous {@code bio_prosthetic_hand}):
 * <ul>
 *     <li>Left-click melee: Laceration-scaled rending bonus damage + biological bleed DOT.</li>
 *     <li>Right-click: Predator Pounce &amp; Cross-Rend forward lunge with frontal cleave and lifesteal.</li>
 * </ul>
 */
public class AlienClawHandItem extends Item implements IAlienHandWeapon {
    private static final int POUNCE_COOLDOWN_TICKS = 35;

    public AlienClawHandItem(Properties properties) {
        super(properties);
    }

    @Override
    public void onAlienMeleeHit(ServerPlayer player,
                                LivingEntity target,
                                IBodyModificationCapability cap,
                                ProstheticSlot handSlot,
                                ItemStack prostheticStack,
                                LivingHurtEvent event) {
        if (player == null || target == null || cap == null || !target.isAlive()) {
            return;
        }
        LimbState handState = cap.getLimbState(handSlot);
        float stabilityMult = Mth.clamp(handState.getStability() / 100.0f, 0.25f, 1.0f);
        float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
        float laceration = (float) player.getAttributeValue(ModAttributes.LACERATION.get());

        float bonus = (GrowthFormulaHelper.computeEffectiveDamage(
                3.0f, 0.65f, 0.50f, cap, player, bioSU, 0.0f) + 0.45f * laceration) * stabilityMult;
        if (bonus > 0.1f) {
            event.setAmount(event.getAmount() + bonus);
        }

        float bleedPerSec = Math.max(0.8f, (1.2f + 0.20f * laceration) * stabilityMult);
        UpperLimbWeaponHandler.applyBleed(target, bleedPerSec, 80);

        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ModParticles.ALIEN_SLASH_ARC.get(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    1, 0.0, 0.0, 0.0, 0.0);
            serverLevel.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    8, 0.3, 0.3, 0.3, 0.05);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> onAlienRightClick(Level level,
                                                                Player player,
                                                                InteractionHand hand,
                                                                ItemStack boundStack,
                                                                ProstheticSlot handSlot,
                                                                ItemStack prostheticStack) {
        if (level.isClientSide()) {
            return InteractionResultHolder.success(boundStack);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(boundStack);
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(serverPlayer).resolve().orElse(null);
        if (cap == null) {
            return InteractionResultHolder.pass(boundStack);
        }

        LimbState handState = cap.getLimbState(handSlot);
        float stabilityMult = Mth.clamp(handState.getStability() / 100.0f, 0.25f, 1.0f);
        float bioSU = BioOrganHandler.getBioEquivalentSU(serverPlayer, cap);
        float laceration = (float) serverPlayer.getAttributeValue(ModAttributes.LACERATION.get());

        boolean empowered = false;
        IBiomassBridge bridge = BiomassBridgeRegistry.get();
        int bioCost = Math.max(1, Math.round(2.0f * BioOrganHandler.getBiomassCostDiscount(cap)));
        if (bridge.isFungified(serverPlayer) && bridge.consumeBiomass(serverPlayer, bioCost)) {
            empowered = true;
        } else {
            serverPlayer.causeFoodExhaustion(1.5f);
        }

        float lungeSpeed = Math.min(1.45f,
                GrowthFormulaHelper.computeScaledEffect(0.85f, 0.35f, 0.25f, cap, bioSU, 0.0f) * stabilityMult);
        Vec3 look = serverPlayer.getLookAngle().normalize();
        Vec3 push = new Vec3(look.x * lungeSpeed, Math.max(0.22, look.y * lungeSpeed * 0.6 + 0.18), look.z * lungeSpeed);
        serverPlayer.setDeltaMovement(serverPlayer.getDeltaMovement().scale(0.25).add(push));
        serverPlayer.hurtMarked = true;

        float baseDmg = GrowthFormulaHelper.computeEffectiveDamage(
                5.5f, 0.75f, 0.55f, cap, serverPlayer, bioSU, 0.0f);
        float cleaveDmg = (baseDmg + 0.65f * laceration) * stabilityMult * (empowered ? 1.35f : 1.0f);
        float bleedDmg = Math.max(1.0f, (1.6f + 0.25f * laceration) * stabilityMult);

        Vec3 center = serverPlayer.getEyePosition().add(look.scale(1.6));
        AABB box = new AABB(center, center).inflate(2.2);
        List<LivingEntity> targets = serverPlayer.level().getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e != serverPlayer && e.isAlive() && !e.isAlliedTo(serverPlayer)
        );

        float totalDealt = 0.0f;
        for (LivingEntity target : targets) {
            if (target.distanceToSqr(serverPlayer) > 3.6 * 3.6) {
                continue;
            }
            if (BioOrganHandler.dealBioProcDamage(serverPlayer, target, cleaveDmg, false)) {
                totalDealt += cleaveDmg;
                UpperLimbWeaponHandler.applyBleed(target, bleedDmg, 100);
            }
        }

        if (totalDealt > 0.0f) {
            float heal = Math.min(8.0f, totalDealt * 0.20f);
            serverPlayer.heal(heal);
            BodyDamageUtil.healBodyPart(serverPlayer, handSlot.getBodyPart(), heal * 0.75f);
        }

        ServerLevel serverLevel = serverPlayer.serverLevel();
        serverLevel.sendParticles(ModParticles.ALIEN_SLASH_ARC.get(),
                center.x, center.y, center.z, 3, 0.4, 0.25, 0.4, 0.0);
        serverLevel.sendParticles(ParticleTypes.CRIMSON_SPORE,
                center.x, center.y, center.z, 14, 0.6, 0.4, 0.6, 0.08);
        serverLevel.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 0.75f);

        serverPlayer.getCooldowns().addCooldown(boundStack.getItem(), POUNCE_COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(boundStack, false);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.alien_claw_hand")
                .withStyle(ChatFormatting.DARK_PURPLE));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
