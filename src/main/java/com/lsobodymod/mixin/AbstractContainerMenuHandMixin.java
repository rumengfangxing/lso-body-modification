package com.lsobodymod.mixin;

import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.logic.HandLockHandler;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents moving, dragging, quick-moving, throwing, or F-key swapping
 * {@link BoundAlienHandItem} out of the player's offhand slot in any container menu.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuHandMixin {

    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Shadow
    public abstract ItemStack getCarried();

    @Shadow
    public abstract void broadcastFullState();

    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void lsobodymod$onDoClick(int slotId, int button, ClickType clickType, Player player, CallbackInfo ci) {
        if (player == null) {
            return;
        }

        boolean offhandLocked = HandLockHandler.hasAlienHand(player) || HandLockHandler.isOffhandAmputated(player);

        // Block F-key offhand swap (button == 40) from any slot when offhand is locked.
        if (clickType == ClickType.SWAP && button == Inventory.SLOT_OFFHAND) {
            if (offhandLocked || BoundAlienHandItem.isBoundAlienHand(player.getInventory().getItem(Inventory.SLOT_OFFHAND))) {
                lsobodymod$cancelAndSync(player, ci);
                return;
            }
        }

        // Block hotbar 1-9 SWAP (button 0..8) if hotbar slot holds a bound alien hand.
        if (clickType == ClickType.SWAP && button >= 0 && button <= 8) {
            if (BoundAlienHandItem.isBoundAlienHand(player.getInventory().getItem(button))) {
                lsobodymod$cancelAndSync(player, ci);
                return;
            }
        }

        // Block any interaction with a slot holding a bound alien hand or the player's offhand slot when locked.
        if (slotId >= 0 && slotId < this.slots.size()) {
            Slot slot = this.slots.get(slotId);
            ItemStack slotStack = slot.getItem();
            boolean isPlayerOffhandSlot = (slot.container == player.getInventory()
                    && slot.getContainerSlot() == Inventory.SLOT_OFFHAND)
                    || ((Object) this == player.inventoryMenu && slotId == 45);
            boolean isLockedOffhand = isPlayerOffhandSlot
                    && (offhandLocked || BoundAlienHandItem.isBoundAlienHand(slotStack));
            if (isLockedOffhand || BoundAlienHandItem.isBoundAlienHand(slotStack)) {
                lsobodymod$cancelAndSync(player, ci);
                return;
            }
        }

        // Safety guard: never allow placing/dragging a bound alien hand if carried.
        if (BoundAlienHandItem.isBoundAlienHand(this.getCarried())) {
            lsobodymod$cancelAndSync(player, ci);
        }
    }

    @Unique
    private void lsobodymod$cancelAndSync(Player player, CallbackInfo ci) {
        ci.cancel();
        if (player instanceof ServerPlayer serverPlayer) {
            this.broadcastFullState();
            if ((Object) this != serverPlayer.inventoryMenu) {
                serverPlayer.inventoryMenu.broadcastFullState();
            }
        }
    }
}
