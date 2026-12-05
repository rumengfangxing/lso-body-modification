package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.registry.ModTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingSwapItemsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Enforces offhand locking with {@link BoundAlienHandItem} and automatic main-arm L/R swapping
 * when an alien hand prosthetic is equipped on {@link ProstheticSlot#LEFT_HAND} or
 * {@link ProstheticSlot#RIGHT_HAND}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HandLockHandler {

    private HandLockHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        syncHandLock(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        syncHandLock(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        syncHandLock(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide()) {
            syncHandLock(event.player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemToss(ItemTossEvent event) {
        if (BoundAlienHandItem.isBoundAlienHand(event.getEntity().getItem())) {
            event.setCanceled(true);
            if (!event.getPlayer().level().isClientSide()) {
                syncHandLock(event.getPlayer());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide()) {
            boolean changed = scrubStrayBoundItems(player);
            if (clearOffhandBound(player)) {
                changed = true;
            }
            if (changed) {
                player.getInventory().setChanged();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player) {
            event.getDrops().removeIf(drop -> BoundAlienHandItem.isBoundAlienHand(drop.getItem()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingSwapItems(LivingSwapItemsEvent.Hands event) {
        if (event.getEntity() instanceof Player player) {
            if (BoundAlienHandItem.isBoundAlienHand(player.getOffhandItem())
                    || BoundAlienHandItem.isBoundAlienHand(player.getMainHandItem())
                    || isOffhandAmputated(player)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (shouldCancelEntityInteract(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            boolean weaponOffhand = event.getHand() == InteractionHand.OFF_HAND
                    && BoundAlienHandItem.hasAlienWeapon(event.getEntity().getOffhandItem());
            event.setCancellationResult(weaponOffhand ? InteractionResult.PASS : InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (shouldCancelEntityInteract(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            boolean weaponOffhand = event.getHand() == InteractionHand.OFF_HAND
                    && BoundAlienHandItem.hasAlienWeapon(event.getEntity().getOffhandItem());
            event.setCancellationResult(weaponOffhand ? InteractionResult.PASS : InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (shouldCancelEntityInteract(event.getEntity(), event.getHand())) {
            boolean weaponOffhand = event.getHand() == InteractionHand.OFF_HAND
                    && BoundAlienHandItem.hasAlienWeapon(event.getEntity().getOffhandItem());
            if (weaponOffhand) {
                event.setUseBlock(Event.Result.DENY);
                event.setUseItem(Event.Result.ALLOW);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        }
    }

    private static boolean shouldCancelEntityInteract(Player player, InteractionHand hand) {
        if (player == null) {
            return false;
        }
        return BoundAlienHandItem.isBoundAlienHand(player.getItemInHand(hand))
                || (hand == InteractionHand.OFF_HAND && BoundAlienHandItem.isBoundAlienHand(player.getOffhandItem()));
    }

    /**
     * Returns true if the capability currently has an alien hand prosthetic equipped on either hand.
     */
    public static boolean hasAlienHand(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        return isAlienHand(cap, ProstheticSlot.LEFT_HAND) || isAlienHand(cap, ProstheticSlot.RIGHT_HAND);
    }

    /**
     * Returns true if the player currently has an alien hand prosthetic equipped on either hand.
     */
    public static boolean hasAlienHand(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return hasAlienHand(cap);
    }

    /**
     * Returns true when no alien hand is equipped and at least one hand/arm is non-dexterous (amputated),
     * meaning the offhand slot corresponds to an amputated hand and must remain empty.
     */
    public static boolean isOffhandAmputated(IBodyModificationCapability cap) {
        if (cap == null || hasAlienHand(cap)) {
            return false;
        }
        return !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.LEFT_HAND)
                || !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.RIGHT_HAND);
    }

    /**
     * Returns true when the player's offhand corresponds to an amputated hand/arm.
     */
    public static boolean isOffhandAmputated(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return isOffhandAmputated(cap);
    }

    /**
     * Returns true if the right hand is non-dexterous (alien hand or amputated arm/hand) while
     * the left hand is dexterous, requiring the player's main arm to be forced to {@link HumanoidArm#LEFT}.
     */
    public static boolean shouldForceLeftMainArm(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        return !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.RIGHT_HAND)
                && SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.LEFT_HAND);
    }

    /**
     * Returns true if the player's main arm should be forced to {@link HumanoidArm#LEFT}.
     */
    public static boolean shouldForceLeftMainArm(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return shouldForceLeftMainArm(cap);
    }

    /**
     * Synchronizes the player's offhand bound alien hand and main-arm handedness with their
     * {@link IBodyModificationCapability} hand states.
     */
    public static void syncHandLock(Player player) {
        if (player == null || player.level().isClientSide() || !player.isAlive() || player.isDeadOrDying()) {
            return;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        boolean leftAlien = isAlienHand(cap, ProstheticSlot.LEFT_HAND);
        boolean rightAlien = isAlienHand(cap, ProstheticSlot.RIGHT_HAND);

        boolean changed = scrubStrayBoundItems(player);

        if (leftAlien || rightAlien) {
            ProstheticSlot alienSlot = (rightAlien && !leftAlien) ? ProstheticSlot.RIGHT_HAND : ProstheticSlot.LEFT_HAND;
            ItemStack sourceProsthetic = cap.getLimbState(alienSlot).getProstheticStack();
            if (ensureOffhandBound(player, alienSlot.getSide(), sourceProsthetic)) {
                changed = true;
            }
        } else {
            if (clearOffhandBound(player)) {
                changed = true;
            }
            if (isOffhandAmputated(cap) && ejectOffhandItem(player)) {
                changed = true;
            }
        }

        syncMainArm(player, cap, shouldForceLeftMainArm(cap));

        if (changed) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    private static boolean isAlienHand(IBodyModificationCapability cap, ProstheticSlot slot) {
        ProstheticSlot parentArm = (slot == ProstheticSlot.LEFT_HAND) ? ProstheticSlot.LEFT_ARM
                : (slot == ProstheticSlot.RIGHT_HAND) ? ProstheticSlot.RIGHT_ARM : null;
        if (parentArm != null && cap.getLimbState(parentArm).getTrackType() == LimbTrackType.AMPUTATED) {
            return false;
        }
        LimbState state = cap.getLimbState(slot);
        if (state.isAmputated()) {
            return false;
        }
        ItemStack stack = state.getProstheticStack();
        return !stack.isEmpty() && stack.is(ModTags.Items.PROSTHETICS_ALIEN_HAND);
    }

    private static boolean scrubStrayBoundItems(Player player) {
        boolean changed = false;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            if (BoundAlienHandItem.isBoundAlienHand(inv.items.get(i))) {
                inv.items.set(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        for (int i = 0; i < inv.armor.size(); i++) {
            if (BoundAlienHandItem.isBoundAlienHand(inv.armor.get(i))) {
                inv.armor.set(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (BoundAlienHandItem.isBoundAlienHand(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        return changed;
    }

    private static boolean ensureOffhandBound(Player player, LimbSide side, ItemStack sourceProsthetic) {
        Inventory inv = player.getInventory();
        ItemStack currentOffhand = inv.offhand.get(0);

        String expectedSourceItem = "";
        if (sourceProsthetic != null && !sourceProsthetic.isEmpty()) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(sourceProsthetic.getItem());
            if (key != null) {
                expectedSourceItem = key.toString();
            }
        }
        boolean expectedCustomName = sourceProsthetic != null && sourceProsthetic.hasCustomHoverName();
        Component expectedHoverName = expectedCustomName ? sourceProsthetic.getHoverName() : null;

        Item expectedProxy = BoundAlienHandItem.resolveBoundProxyItem(sourceProsthetic);

        if (BoundAlienHandItem.isBoundAlienHand(currentOffhand)) {
            CompoundTag tag = currentOffhand.getTag();
            String currentSide = tag != null ? tag.getString(BoundAlienHandItem.TAG_SOURCE_SIDE) : "";
            String currentSourceItem = tag != null ? tag.getString(BoundAlienHandItem.TAG_SOURCE_ITEM) : "";
            boolean sameProxy = currentOffhand.is(expectedProxy);
            boolean sameSide = side.name().equals(currentSide);
            boolean sameItem = expectedSourceItem.equals(currentSourceItem);
            boolean sameName = expectedCustomName
                    ? (currentOffhand.hasCustomHoverName() && expectedHoverName.equals(currentOffhand.getHoverName()))
                    : !currentOffhand.hasCustomHoverName();
            if (sameProxy && sameSide && sameItem && sameName) {
                return false;
            }
        } else if (!currentOffhand.isEmpty()) {
            ItemStack ejected = currentOffhand.copy();
            if (!inv.add(ejected)) {
                player.drop(ejected, false);
            }
        }

        inv.offhand.set(0, BoundAlienHandItem.createForHand(side, sourceProsthetic));
        return true;
    }

    private static boolean clearOffhandBound(Player player) {
        Inventory inv = player.getInventory();
        if (BoundAlienHandItem.isBoundAlienHand(inv.offhand.get(0))) {
            inv.offhand.set(0, ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    private static boolean ejectOffhandItem(Player player) {
        Inventory inv = player.getInventory();
        ItemStack currentOffhand = inv.offhand.get(0);
        if (currentOffhand.isEmpty()) {
            return false;
        }
        ItemStack ejected = currentOffhand.copy();
        inv.offhand.set(0, ItemStack.EMPTY);
        if (!inv.add(ejected)) {
            player.drop(ejected, false);
        }
        return true;
    }

    private static void syncMainArm(Player player, IBodyModificationCapability cap, boolean forceLeftMainArm) {
        if (forceLeftMainArm) {
            if (!cap.isMainArmForced()) {
                cap.setSavedMainArm(player.getMainArm());
                cap.setMainArmForced(true);
                cap.markDirty();
            }
            if (player.getMainArm() != HumanoidArm.LEFT) {
                player.setMainArm(HumanoidArm.LEFT);
            }
        } else if (cap.isMainArmForced()) {
            HumanoidArm restored = cap.getSavedMainArm();
            if (restored == null) {
                restored = HumanoidArm.RIGHT;
            }
            if (player.getMainArm() != restored) {
                player.setMainArm(restored);
            }
            cap.setMainArmForced(false);
            cap.markDirty();
        }
    }
}
