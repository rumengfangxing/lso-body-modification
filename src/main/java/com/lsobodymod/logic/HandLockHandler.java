package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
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
 * Enforces offhand locking with {@link BoundAlienHandItem}, automatic main-arm L/R swapping,
 * and capability-driven {@link com.lsobodymod.api.BodyCapability#FINE_MANIPULATION} rules
 * for handless, dual-alien-hand, and shoulder-auxiliary-arm builds.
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
            boolean changed = scrubStrayBoundItems(player, false);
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
        Player player = event.getEntity();
        if (shouldCancelEntityInteract(player, event.getHand())) {
            boolean weaponOffhand = event.getHand() == InteractionHand.OFF_HAND
                    && BoundAlienHandItem.hasAlienWeapon(player.getOffhandItem());
            if (weaponOffhand) {
                event.setUseBlock(Event.Result.DENY);
                event.setUseItem(Event.Result.ALLOW);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
            return;
        }
        // Without FINE_MANIPULATION (no dexterous hand AND no shoulder auxiliary arm/tendril),
        // block fine item placement/use on blocks (still allow edible items to prevent starvation softlock).
        if (isMissingFineManipulationForStack(player, event.getItemStack())) {
            event.setUseItem(Event.Result.DENY);
            if (!player.level().isClientSide() && player.tickCount % 20 == 0) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.no_fine_manipulation"), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (isMissingFineManipulationForStack(player, event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            if (!player.level().isClientSide() && player.tickCount % 20 == 0) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.no_fine_manipulation"), true);
            }
        }
    }

    private static boolean isMissingFineManipulationForStack(Player player, ItemStack stack) {
        if (player == null || player.isCreative() || player.isSpectator() || stack == null || stack.isEmpty()) {
            return false;
        }
        if (BoundAlienHandItem.isBoundAlienHand(stack)) {
            return false;
        }
        // Allow food, drinks (water bottles/potions/canteens), and bandages even without hands so players never starve/thirst/heal softlock.
        if (stack.isEdible()
                || stack.getUseAnimation() == net.minecraft.world.item.UseAnim.DRINK
                || stack.getItem() instanceof sfiomn.legendarysurvivaloverhaul.common.items.heal.BodyHealingItem) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null && !BodyModApi.hasFineManipulation(player, cap);
    }

    private static boolean shouldCancelEntityInteract(Player player, InteractionHand hand) {
        if (player == null) {
            return false;
        }
        return BoundAlienHandItem.isBoundAlienHand(player.getItemInHand(hand))
                || (hand == InteractionHand.OFF_HAND && BoundAlienHandItem.isBoundAlienHand(player.getOffhandItem()));
    }

    public static boolean hasAlienHand(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        return isAlienHand(cap, ProstheticSlot.LEFT_HAND) || isAlienHand(cap, ProstheticSlot.RIGHT_HAND);
    }

    public static boolean hasAlienHand(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return hasAlienHand(cap);
    }

    public static boolean isOffhandAmputated(IBodyModificationCapability cap) {
        if (cap == null || hasAlienHand(cap)) {
            return false;
        }
        return !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.LEFT_HAND)
                || !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.RIGHT_HAND);
    }

    public static boolean isOffhandAmputated(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return isOffhandAmputated(cap);
    }

    public static boolean shouldForceLeftMainArm(IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        return !SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.RIGHT_HAND)
                && SlotCompatibilityValidator.isHandDexterous(cap, ProstheticSlot.LEFT_HAND);
    }

    public static boolean shouldForceLeftMainArm(Player player) {
        if (player == null) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return shouldForceLeftMainArm(cap);
    }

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

        boolean dualAlien = leftAlien && rightAlien;
        boolean changed = scrubStrayBoundItems(player, dualAlien);

        if (dualAlien) {
            // Dual alien hands: bind LEFT_HAND to offhand and RIGHT_HAND to selected mainhand slot when empty/already bound.
            ItemStack leftSource = cap.getLimbState(ProstheticSlot.LEFT_HAND).getProstheticStack();
            if (ensureOffhandBound(player, LimbSide.LEFT, leftSource)) {
                changed = true;
            }
            ItemStack rightSource = cap.getLimbState(ProstheticSlot.RIGHT_HAND).getProstheticStack();
            if (ensureMainhandBoundIfFree(player, LimbSide.RIGHT, rightSource)) {
                changed = true;
            }
        } else if (leftAlien || rightAlien) {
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

    private static boolean scrubStrayBoundItems(Player player, boolean allowSelectedMainhandRight) {
        boolean changed = false;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack s = inv.items.get(i);
            if (BoundAlienHandItem.isBoundAlienHand(s)) {
                if (allowSelectedMainhandRight && i == inv.selected) {
                    CompoundTag tag = s.getTag();
                    if (tag != null && "RIGHT".equals(tag.getString(BoundAlienHandItem.TAG_SOURCE_SIDE))) {
                        continue;
                    }
                }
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

    private static boolean ensureMainhandBoundIfFree(Player player, LimbSide side, ItemStack sourceProsthetic) {
        Inventory inv = player.getInventory();
        int sel = inv.selected;
        if (sel < 0 || sel >= inv.items.size()) {
            return false;
        }
        ItemStack current = inv.items.get(sel);
        if (!current.isEmpty() && !BoundAlienHandItem.isBoundAlienHand(current)) {
            return false;
        }
        String expectedSourceItem = "";
        if (sourceProsthetic != null && !sourceProsthetic.isEmpty()) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(sourceProsthetic.getItem());
            if (key != null) {
                expectedSourceItem = key.toString();
            }
        }
        Item expectedProxy = BoundAlienHandItem.resolveBoundProxyItem(sourceProsthetic);
        if (BoundAlienHandItem.isBoundAlienHand(current)) {
            CompoundTag tag = current.getTag();
            String currentSide = tag != null ? tag.getString(BoundAlienHandItem.TAG_SOURCE_SIDE) : "";
            String currentSourceItem = tag != null ? tag.getString(BoundAlienHandItem.TAG_SOURCE_ITEM) : "";
            if (current.is(expectedProxy) && side.name().equals(currentSide) && expectedSourceItem.equals(currentSourceItem)) {
                return false;
            }
        }
        inv.items.set(sel, BoundAlienHandItem.createForHand(side, sourceProsthetic));
        return true;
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
