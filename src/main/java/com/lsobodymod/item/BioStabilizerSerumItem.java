package com.lsobodymod.item;

import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.BioOrganHandler;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Surgical anti-rejection stabilizer &amp; organ purification serum ({@code bio_stabilizer_serum}).
 * Also provides static compatibility helpers for optional Biomancy serums/additives tagged under
 * {@link ModTags.Items#BIO_STABILIZERS}.
 */
public class BioStabilizerSerumItem extends Item {
    private static final ResourceLocation BIOMANCY_VIAL_ID = new ResourceLocation("biomancy", "vial");

    public BioStabilizerSerumItem(Properties properties) {
        super(properties);
    }

    public static boolean isStabilizer(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModTags.Items.BIO_STABILIZERS);
    }

    public static ItemStack getContainerRemainder(@Nullable ItemStack stabilizerStack) {
        if (stabilizerStack == null || stabilizerStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (stabilizerStack.is(ModItems.BIO_STABILIZER_SERUM.get())) {
            return new ItemStack(Items.GLASS_BOTTLE);
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stabilizerStack.getItem());
        if (key != null && "biomancy".equals(key.getNamespace())) {
            Item vial = ForgeRegistries.ITEMS.getValue(BIOMANCY_VIAL_ID);
            if (vial != null && vial != Items.AIR) {
                return new ItemStack(vial);
            }
        }
        return stabilizerStack.getCraftingRemainingItem();
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack serumStack, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY || slot == null || !slot.hasItem()) {
            return false;
        }
        ItemStack target = slot.getItem();
        if (!target.is(ModTags.Items.ORGANS_BIO) || BioOrganItem.isPurified(target)) {
            return false;
        }
        BioOrganItem.setPurified(target, true);
        slot.setChanged();
        ItemStack remainder = getContainerRemainder(serumStack);
        serumStack.shrink(1);
        if (!remainder.isEmpty()) {
            if (!player.getInventory().add(remainder)) {
                player.drop(remainder, false);
            }
        }
        player.playSound(SoundEvents.BREWING_STAND_BREW, 0.7f, 1.15f);
        return true;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 24;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity living) {
        if (living instanceof ServerPlayer player) {
            BodyModificationProvider.get(player).ifPresent(cap -> {
                float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
                float gain = GrowthFormulaHelper.computeScaledEffect(22.0f, 0.40f, 0.20f, cap, bioSU, 0.0f);
                boolean changed = false;
                for (ProstheticSlot slot : ProstheticSlot.values()) {
                    LimbState limb = cap.getLimbState(slot);
                    if (limb.getTrackType() == LimbTrackType.BIO_PROSTHETIC && limb.getStability() < 100.0f) {
                        limb.setStability(limb.getStability() + gain);
                        changed = true;
                    }
                }
                for (InterfaceSlot iface : InterfaceSlot.values()) {
                    OrganMountState mount = cap.getOrganMount(iface);
                    if (mount.hasOrgan()
                            && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)
                            && mount.getLocalStability() < 100.0f) {
                        mount.setLocalStability(mount.getLocalStability() + gain);
                        changed = true;
                    }
                }
                if (changed) {
                    PlayerLimbsMenu.syncCapability(player, cap);
                }
            });
            player.removeEffect(MobEffects.CONFUSION);
            player.removeEffect(MobEffects.WEAKNESS);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
                ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                if (stack.isEmpty()) {
                    return bottle;
                }
                if (!player.getInventory().add(bottle)) {
                    player.drop(bottle, false);
                }
            }
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.bio_stabilizer_serum")
                .withStyle(ChatFormatting.GREEN));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
