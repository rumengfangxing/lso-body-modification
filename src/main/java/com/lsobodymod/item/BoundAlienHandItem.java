package com.lsobodymod.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.lsobodymod.api.IAlienHandWeapon;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.client.BoundAlienHandClientHelper;
import com.lsobodymod.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unbreakable, bound special weapon/tool representing an equipped alien hand prosthetic
 * locked into the player's offhand slot.
 * <p>
 * Provides melee attribute modifiers for BetterCombat offhand dual-wielding and delegates
 * right-click / charge / channel hooks to {@link IAlienHandWeapon} source prosthetics.
 */
public class BoundAlienHandItem extends Item {
    public static final String TAG_BOUND_ALIEN_HAND = "lsobodymod_bound_alien_hand";
    public static final String TAG_SOURCE_SIDE = "lsobodymod_source_side";
    public static final String TAG_SOURCE_ITEM = "lsobodymod_source_item";

    private static final double DEFAULT_ATTACK_DAMAGE = 5.0D;
    private static final double DEFAULT_ATTACK_SPEED = -2.0D;
    private static final Map<String, Multimap<Attribute, AttributeModifier>> SOURCE_MODIFIERS_CACHE = new ConcurrentHashMap<>();

    private final Multimap<Attribute, AttributeModifier> defaultModifiers;

    public record EquippedAlienWeapon(ProstheticSlot slot, ItemStack prostheticStack, IAlienHandWeapon weapon) {
    }

    public BoundAlienHandItem(Properties properties) {
        super(properties);
        this.defaultModifiers = buildAttackModifiers(DEFAULT_ATTACK_DAMAGE, DEFAULT_ATTACK_SPEED);
    }

    private static Multimap<Attribute, AttributeModifier> buildAttackModifiers(double damage, double speed) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID,
                "Alien hand damage",
                damage,
                AttributeModifier.Operation.ADDITION
        ));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID,
                "Alien hand speed",
                speed,
                AttributeModifier.Operation.ADDITION
        ));
        return builder.build();
    }

    /**
     * Resolves the differentiated bound proxy item matching the given alien hand prosthetic's
     * combat/tool archetype so BetterCombat weapon_attributes and hotbar semantics stay distinct.
     */
    public static Item resolveBoundProxyItem(@Nullable ItemStack prostheticStack) {
        if (prostheticStack == null || prostheticStack.isEmpty()) {
            return ModItems.BOUND_ALIEN_HAND.get();
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(prostheticStack.getItem());
        if (key == null) {
            return ModItems.BOUND_ALIEN_HAND.get();
        }
        return switch (key.getPath()) {
            case "pile_bunker_fist", "pneumatic_grenade_hand" -> ModItems.BOUND_HEAVY_FIST.get();
            case "crusher_saw_claw" -> ModItems.BOUND_SAW_CLEAVER.get();
            case "mech_tool_hand", "overclocked_tool_hand" -> ModItems.BOUND_MECH_TOOL.get();
            default -> ModItems.BOUND_ALIEN_HAND.get();
        };
    }

    /**
     * Creates a bound alien hand stack linked to the given anatomical side and source prosthetic.
     */
    public static ItemStack createForHand(LimbSide side, ItemStack prostheticStack) {
        ItemStack stack = new ItemStack(resolveBoundProxyItem(prostheticStack));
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

    @Nullable
    public static Item resolveSourceItem(@Nullable ItemStack boundStack) {
        if (!isBoundAlienHand(boundStack) || !boundStack.hasTag() || boundStack.getTag() == null) {
            return null;
        }
        String raw = boundStack.getTag().getString(TAG_SOURCE_ITEM);
        if (raw.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id != null ? ForgeRegistries.ITEMS.getValue(id) : null;
    }

    public static boolean hasAlienWeapon(@Nullable ItemStack boundStack) {
        return resolveSourceItem(boundStack) instanceof IAlienHandWeapon;
    }

    @Nullable
    public static EquippedAlienWeapon resolveEquippedWeapon(@Nullable Player player, @Nullable ItemStack boundStack) {
        if (player == null || !isBoundAlienHand(boundStack)) {
            return null;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return null;
        }
        ProstheticSlot preferred = null;
        if (boundStack.hasTag() && boundStack.getTag() != null) {
            String sideStr = boundStack.getTag().getString(TAG_SOURCE_SIDE);
            if ("LEFT".equalsIgnoreCase(sideStr)) {
                preferred = ProstheticSlot.LEFT_HAND;
            } else if ("RIGHT".equalsIgnoreCase(sideStr)) {
                preferred = ProstheticSlot.RIGHT_HAND;
            }
        }
        ProstheticSlot[] order = preferred == ProstheticSlot.RIGHT_HAND
                ? new ProstheticSlot[]{ProstheticSlot.RIGHT_HAND, ProstheticSlot.LEFT_HAND}
                : new ProstheticSlot[]{ProstheticSlot.LEFT_HAND, ProstheticSlot.RIGHT_HAND};

        for (ProstheticSlot slot : order) {
            ProstheticSlot armSlot = slot == ProstheticSlot.LEFT_HAND ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            LimbState arm = cap.getLimbState(armSlot);
            if (arm.isAmputated() || (arm.getTrackType() == LimbTrackType.MECH_PROSTHETIC && arm.getStructuralDurability() <= 0.0f)) {
                continue;
            }
            LimbState hand = cap.getLimbState(slot);
            if (hand.isAmputated()) {
                continue;
            }
            if (hand.getTrackType() == LimbTrackType.MECH_PROSTHETIC && hand.getStructuralDurability() <= 0.0f) {
                continue;
            }
            ItemStack equipped = hand.getProstheticStack();
            if (!equipped.isEmpty() && equipped.getItem() instanceof IAlienHandWeapon weapon) {
                return new EquippedAlienWeapon(slot, equipped, weapon);
            }
        }
        return null;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND) {
            return this.defaultModifiers;
        }
        return super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        Item src = resolveSourceItem(stack);
        if (src == null) {
            return this.defaultModifiers;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(src);
        if (key == null) {
            return this.defaultModifiers;
        }
        return SOURCE_MODIFIERS_CACHE.computeIfAbsent(key.getPath(), path -> switch (path) {
            case "pile_bunker_fist" -> buildAttackModifiers(7.0D, -2.6D);
            case "railgun_arc_claw" -> buildAttackModifiers(6.5D, -2.0D);
            case "crusher_saw_claw" -> buildAttackModifiers(5.5D, -2.1D);
            case "alien_claw_hand" -> buildAttackModifiers(5.0D, -1.8D);
            case "overclocked_tool_hand" -> buildAttackModifiers(4.5D, -1.9D);
            case "pneumatic_grenade_hand" -> buildAttackModifiers(4.0D, -2.4D);
            case "mech_tool_hand" -> buildAttackModifiers(3.0D, -2.2D);
            default -> this.defaultModifiers;
        });
    }

    @Override
    public Component getName(ItemStack stack) {
        if (!stack.hasCustomHoverName()) {
            Item src = resolveSourceItem(stack);
            if (src != null && !(src instanceof BoundAlienHandItem)) {
                return Component.translatable("item.lsobodymod.bound_proxy_format", src.getDescription());
            }
        }
        return super.getName(stack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            return BoundAlienHandClientHelper.isBarVisible(stack);
        }
        return false;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            return BoundAlienHandClientHelper.getBarWidth(stack);
        }
        return 0;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            return BoundAlienHandClientHelper.getBarColor(stack);
        }
        return super.getBarColor(stack);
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
    public int getUseDuration(ItemStack stack) {
        Item source = resolveSourceItem(stack);
        if (source instanceof IAlienHandWeapon weapon) {
            return weapon.getAlienUseDuration(new ItemStack(source));
        }
        return super.getUseDuration(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        Item source = resolveSourceItem(stack);
        if (source instanceof IAlienHandWeapon weapon) {
            return weapon.getAlienUseAnim(new ItemStack(source));
        }
        return super.getUseAnimation(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.OFF_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        return onAlienHandUse(level, player, hand, stack);
    }

    protected InteractionResultHolder<ItemStack> onAlienHandUse(Level level, Player player, InteractionHand hand, ItemStack stack) {
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        EquippedAlienWeapon eq = resolveEquippedWeapon(player, stack);
        if (eq != null) {
            return eq.weapon().onAlienRightClick(level, player, hand, stack, eq.slot(), eq.prostheticStack());
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (living instanceof Player player) {
            EquippedAlienWeapon eq = resolveEquippedWeapon(player, stack);
            if (eq != null) {
                eq.weapon().onAlienUseTick(level, living, stack, eq.slot(), eq.prostheticStack(), remainingUseDuration);
                return;
            }
        }
        super.onUseTick(level, living, stack, remainingUseDuration);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeLeft) {
        if (living instanceof Player player) {
            EquippedAlienWeapon eq = resolveEquippedWeapon(player, stack);
            if (eq != null) {
                eq.weapon().onAlienReleaseUsing(stack, level, living, eq.slot(), eq.prostheticStack(), timeLeft);
                return;
            }
        }
        super.releaseUsing(stack, level, living, timeLeft);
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
        Item src = resolveSourceItem(stack);
        if (src != null && !(src instanceof BoundAlienHandItem)) {
            src.appendHoverText(new ItemStack(src), level, tooltip, flag);
        }
        tooltip.add(Component.translatable("tooltip.lsobodymod.bound_alien_hand").withStyle(ChatFormatting.DARK_PURPLE));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
