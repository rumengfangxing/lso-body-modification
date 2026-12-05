package com.lsobodymod.item;

import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.UpperLimbWeaponHandler;
import com.lsobodymod.menu.PlayerLimbsMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Heavy alien hand launcher ({@code HAND} 异形手):
 * consumes SU and compressed air to fire terrain-safe high-pressure concussive/shrapnel grenades,
 * with a close-quarters concussive melee bash.
 */
public class PneumaticGrenadeHandItem extends Item implements IScaledMechProsthetic, IAlienHandWeapon {
    public PneumaticGrenadeHandItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getBaseDurability(ItemStack stack) {
        return 200.0f;
    }

    @Override
    public float getKMod(ItemStack stack) {
        return 0.45f;
    }

    @Override
    public float getKHp(ItemStack stack) {
        return 0.30f;
    }

    @Override
    public float getArmorBonus(ItemStack stack, float mechCoreEff, float rStress) {
        return (1.5f + 0.8f * mechCoreEff) * (1.0f + 0.20f * rStress);
    }

    @Override
    public InteractionResultHolder<ItemStack> onAlienRightClick(Level level,
                                                                Player player,
                                                                InteractionHand hand,
                                                                ItemStack boundStack,
                                                                ProstheticSlot handSlot,
                                                                ItemStack prostheticStack) {
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
            return InteractionResultHolder.pass(boundStack);
        }

        boolean canPay = cap.getAirBuffer() >= 6.0f
                || PowerAndCoreLogic.getEffectiveAvailablePower(cap, handSlot) >= 10.0f;
        if (!canPay) {
            return InteractionResultHolder.pass(boundStack);
        }

        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            boolean paid = false;
            if (cap.getAirBuffer() >= 6.0f) {
                paid = PowerAndCoreLogic.consumeAirShield(cap, 6.0f) > 0.0f;
                PowerAndCoreLogic.consumePower(cap, handSlot, 3.0f);
            } else {
                paid = PowerAndCoreLogic.consumePower(cap, handSlot, 10.0f);
            }
            if (!paid) {
                return InteractionResultHolder.pass(boundStack);
            }

            float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
            float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
            float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));

            float blastDmg = GrowthFormulaHelper.computeEffectiveDamage(
                    7.0f * conduction, 0.50f, 0.65f, cap, player, availSU, upkeepSU);
            float blastRadius = GrowthFormulaHelper.computeScaledEffect(
                    3.2f, 0.25f, 0.30f, cap, availSU, upkeepSU);

            Snowball grenade = new Snowball(level, player);
            grenade.setItem(new ItemStack(this));
            grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.45f * Math.max(0.85f, conduction), 0.8f);
            CompoundTag data = grenade.getPersistentData();
            data.putBoolean(UpperLimbWeaponHandler.TAG_PNEUMATIC_GRENADE, true);
            data.putFloat(UpperLimbWeaponHandler.TAG_GRENADE_DAMAGE, blastDmg);
            data.putFloat(UpperLimbWeaponHandler.TAG_GRENADE_RADIUS, blastRadius);
            level.addFreshEntity(grenade);

            level.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.85f, 0.85f);
            level.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
                    SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.65f, 1.15f);
            player.getCooldowns().addCooldown(boundStack.getItem(), 35);
            PlayerLimbsMenu.syncCapability(serverPlayer, cap);
        }

        return InteractionResultHolder.sidedSuccess(boundStack, level.isClientSide());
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
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float conduction = Math.max(0.75f, PowerAndCoreLogic.getArmConductionMultiplier(cap, handSlot));
        float bashDmg = GrowthFormulaHelper.computeEffectiveDamage(
                2.0f * conduction, 0.35f, 0.45f, cap, player, availSU, upkeepSU);
        event.setAmount(event.getAmount() + bashDmg);
        Vec3 push = player.getLookAngle().normalize().scale(0.65 * conduction);
        target.setDeltaMovement(target.getDeltaMovement().add(push.x, 0.22, push.z));
        target.hurtMarked = true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.pneumatic_grenade_hand").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(
                "tooltip.lsobodymod.material_scaling",
                Math.round(getBaseDurability(stack)),
                String.format("%.2f", getKMod(stack)),
                String.format("%.2f", getKHp(stack))
        ).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
