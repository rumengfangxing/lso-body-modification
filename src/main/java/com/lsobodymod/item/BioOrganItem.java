package com.lsobodymod.item;

import com.lsobodymod.api.IBodyModSkillProvider;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.logic.BioOrganHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Biological organ item representing the 11 Bio Organ prototypes with
 * anti-rejection purification ({@code lsobodymod_purified}), {@code SlotContext}
 * site differentiation tooltips, and {@link IBodyModSkillProvider} active skill delegation.
 */
public class BioOrganItem extends Item implements IBodyModSkillProvider {
    public static final String TAG_PURIFIED = "lsobodymod_purified";

    public enum BioOrganType {
        INFECTION_CORE("infection_core", ChatFormatting.GREEN, false),
        CALCIFIED_CORE("calcified_core", ChatFormatting.WHITE, false),
        FLESH_CORE("flesh_core", ChatFormatting.RED, false),
        BONE_CLAW("bone_claw", ChatFormatting.GRAY, false),
        HOOK_SCYTHE("hook_scythe", ChatFormatting.DARK_RED, true),
        VENOM_GLAND("venom_gland", ChatFormatting.DARK_GREEN, false),
        BIOMASS_CANNON("biomass_cannon", ChatFormatting.YELLOW, true),
        ABYSSAL_MAW("abyssal_maw", ChatFormatting.DARK_PURPLE, true),
        BROOD_POUCH("brood_pouch", ChatFormatting.LIGHT_PURPLE, false),
        FUNGAL_SAC("fungal_sac", ChatFormatting.AQUA, true),
        MARTYRS_PROOF("martyrs_proof", ChatFormatting.GOLD, false);

        private final String id;
        private final ChatFormatting color;
        private final boolean hasActiveSkill;

        BioOrganType(String id, ChatFormatting color, boolean hasActiveSkill) {
            this.id = id;
            this.color = color;
            this.hasActiveSkill = hasActiveSkill;
        }

        public String getId() {
            return id;
        }

        public ChatFormatting getColor() {
            return color;
        }

        public boolean hasActiveSkill() {
            return hasActiveSkill;
        }
    }

    private final BioOrganType organType;

    public BioOrganItem(Properties properties, BioOrganType organType) {
        super(properties);
        this.organType = organType;
    }

    public BioOrganType getOrganType() {
        return organType;
    }

    public static boolean isPurified(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || stack.getTag() == null) {
            return false;
        }
        return stack.getTag().getBoolean(TAG_PURIFIED);
    }

    public static void setPurified(@Nullable ItemStack stack, boolean purified) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(TAG_PURIFIED, purified);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack organStack,
                                            ItemStack otherStack,
                                            Slot slot,
                                            ClickAction action,
                                            Player player,
                                            SlotAccess carriedAccess) {
        if (action != ClickAction.SECONDARY || otherStack.isEmpty()) {
            return false;
        }
        if (isPurified(organStack) || !BioStabilizerSerumItem.isStabilizer(otherStack)) {
            return false;
        }

        setPurified(organStack, true);
        ItemStack remainder = BioStabilizerSerumItem.getContainerRemainder(otherStack);
        otherStack.shrink(1);
        if (otherStack.isEmpty()) {
            carriedAccess.set(remainder);
        } else if (!remainder.isEmpty()) {
            if (!player.getInventory().add(remainder)) {
                player.drop(remainder, false);
            }
        }
        slot.setChanged();
        player.playSound(SoundEvents.BREWING_STAND_BREW, 0.7f, 1.15f);
        return true;
    }

    @Override
    public int triggerActiveSkill(ServerPlayer player,
                                  IBodyModificationCapability cap,
                                  ItemStack itemStack,
                                  @Nullable ProstheticSlot limbSlot,
                                  @Nullable InterfaceSlot interfaceSlot) {
        if (!organType.hasActiveSkill() || interfaceSlot == null) {
            return 0;
        }
        return BioOrganHandler.triggerActiveBioOrganSkill(player, cap, organType, interfaceSlot);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (isPurified(stack)) {
            tooltip.add(Component.translatable("tooltip.lsobodymod.bio_organ.purified")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.add(Component.translatable("tooltip.lsobodymod.bio_organ.unpurified")
                    .withStyle(ChatFormatting.RED));
        }
        String keyBase = "tooltip.lsobodymod." + organType.getId().toLowerCase(Locale.ROOT);
        tooltip.add(Component.translatable(keyBase + ".desc").withStyle(organType.getColor()));
        tooltip.add(Component.translatable(keyBase + ".slots").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
