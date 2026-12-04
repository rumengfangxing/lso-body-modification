package com.lsobodymod.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Unbreakable, bound special weapon/tool representing an equipped alien hand prosthetic
 * locked into the player's offhand slot.
 * <p>
 * Provides melee attribute modifiers for BetterCombat offhand dual-wielding and a
 * {@link #use(Level, Player, InteractionHand)} hook for ranged/utility alien hand abilities.
 */
public class BoundAlienHandItem extends Item {
    public static final String TAG_BOUND_ALIEN_HAND = "lsobodymod_bound_alien_hand";
    public static final String TAG_SOURCE_SIDE = "lsobodymod_source_side";
    public static final String TAG_SOURCE_ITEM = "lsobodymod_source_item";

    private static final double DEFAULT_ATTACK_DAMAGE = 5.0D;
    private static final double DEFAULT_ATTACK_SPEED = -2.0D;

    private final Multimap<Attribute, AttributeModifier> defaultModifiers;

    public BoundAlienHandItem(Properties properties) {
        super(properties);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID,
                "Alien hand damage",
                DEFAULT_ATTACK_DAMAGE,
                AttributeModifier.Operation.ADDITION
        ));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID,
                "Alien hand speed",
                DEFAULT_ATTACK_SPEED,
                AttributeModifier.Operation.ADDITION
        ));
        this.defaultModifiers = builder.build();
    }

    /**
     * Creates a bound alien hand stack linked to the given anatomical side and source prosthetic.
     */
    public static ItemStack createForHand(LimbSide side, ItemStack prostheticStack) {
        ItemStack stack = new ItemStack(ModItems.BOUND_ALIEN_HAND.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(TAG_BOUND_ALIEN_HAND, true);
        if (side != null) {
            tag.putString(TAG_SOURCE_SIDE, side.name());
        }
        if (prostheticStack != null && !prostheticStack.isEmpty()) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(prostheticStack.getItem());
            if (key != null) {
                tag.putString(TAG_SOURCE_ITEM, key.toString());
            }
            if (prostheticStack.hasCustomHoverName()) {
                stack.setHoverName(prostheticStack.getHoverName());
            }
        }
        return stack;
    }

    /**
     * Returns true if {@code stack} is a bound alien hand item.
     */
    public static boolean isBoundAlienHand(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof BoundAlienHandItem;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND) {
            return this.defaultModifiers;
        }
        return super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide()) {
            entity.discard();
            return true;
        }
        return super.onEntityItemUpdate(stack, entity);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.OFF_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        return onAlienHandUse(level, player, hand, stack);
    }

    /**
     * Extension hook for ranged or utility alien hand abilities triggered from the offhand.
     */
    protected InteractionResultHolder<ItemStack> onAlienHandUse(Level level, Player player, InteractionHand hand, ItemStack stack) {
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack item, Player player) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lsobodymod.bound_alien_hand").withStyle(ChatFormatting.DARK_PURPLE));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
