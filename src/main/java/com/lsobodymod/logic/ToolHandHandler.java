package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.SyncBodyModificationPacket;
import com.lsobodymod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Handles contextual mining, whole-tree log felling, and mainhand Create single-slot
 * processing when {@code mech_tool_hand} is locked into the offhand and powered by SU.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ToolHandHandler {
    private static final int MAX_TREE_LOGS = 192;
    private static final int MAX_TREE_HORIZONTAL_RADIUS = 12;
    private static final int OVERCLOCKED_TREE_HORIZONTAL_RADIUS = 16;
    private static final int MAX_TREE_BELOW_ORIGIN = 3;
    private static final int MAX_TREE_ABOVE_ORIGIN = 48;
    private static final ThreadLocal<Boolean> FELLING_IN_PROGRESS = ThreadLocal.withInitial(() -> false);

    private ToolHandHandler() {
    }

    /**
     * Returns true when {@code player} has {@code overclocked_tool_hand} bound in offhand with sufficient FE.
     */
    public static boolean isOverclockedToolHandActive(Player player) {
        if (player == null) {
            return false;
        }
        ItemStack offhand = player.getOffhandItem();
        if (!BoundAlienHandItem.isBoundAlienHand(offhand)) {
            return false;
        }
        Item src = BoundAlienHandItem.resolveSourceItem(offhand);
        if (src != ModItems.OVERCLOCKED_TOOL_HAND.get()) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null && cap.getFeBuffer() >= 4;
    }

    /**
     * Returns true when {@code player} has {@code mech_tool_hand} (SU &gt; 0) or
     * {@code overclocked_tool_hand} (FE &ge; 4) bound in offhand.
     */
    public static boolean isToolHandActive(Player player) {
        if (player == null) {
            return false;
        }
        if (isOverclockedToolHandActive(player)) {
            return true;
        }
        ItemStack offhand = player.getOffhandItem();
        if (!BoundAlienHandItem.isBoundAlienHand(offhand)) {
            return false;
        }
        Item src = BoundAlienHandItem.resolveSourceItem(offhand);
        if (src != ModItems.MECH_TOOL_HAND.get()) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null && PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        BlockPos pos = event.getPosition().orElse(BlockPos.ZERO);
        if (event.getState().getDestroySpeed(player.level(), pos) < 0.0f) {
            return;
        }
        if (!isToolHandActive(player)) {
            return;
        }
        boolean overclocked = isOverclockedToolHandActive(player);
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        float rStress = cap != null ? PowerAndCoreLogic.getSurplusStressFactor(player, cap) : 0.0f;
        ProstheticSlot toolHandSlot = player.getMainArm().getOpposite() == net.minecraft.world.entity.HumanoidArm.LEFT
                ? ProstheticSlot.LEFT_HAND
                : ProstheticSlot.RIGHT_HAND;
        float conduction = cap != null ? PowerAndCoreLogic.getArmConductionMultiplier(cap, toolHandSlot) : 1.0f;
        float multiplier = (overclocked ? (4.5f + 8.0f * rStress) : (2.0f + 4.0f * rStress)) * Math.max(0.5f, conduction);
        float minSpeed = (overclocked ? (14.0f + 16.0f * rStress) : (6.0f + 8.0f * rStress)) * Math.max(0.5f, conduction);
        event.setNewSpeed(Math.max(event.getNewSpeed() * multiplier, minSpeed));

        if (player instanceof ServerPlayer serverPlayer && cap != null) {
            int targetAnim = event.getState().is(BlockTags.LOGS) ? 2 : 1;
            boolean stateChanged = cap.getToolHandAnimState() != targetAnim;
            cap.setToolHandAnimState(targetAnim);
            cap.setToolHandAnimTicks(6);
            if (stateChanged) {
                cap.markDirty();
                ModNetwork.sendToTrackingAndSelf(serverPlayer,
                        new SyncBodyModificationPacket(serverPlayer.getId(), cap.serializeNBT()));
                cap.setDirty(false);
            }
        }
    }

    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        if (event.getTargetBlock().getDestroySpeed(player.level(), BlockPos.ZERO) < 0.0f) {
            return;
        }
        if (isToolHandActive(player)) {
            event.setCanHarvest(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (FELLING_IN_PROGRESS.get()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.level().isClientSide() || player.isShiftKeyDown()) {
            return;
        }
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!isToolHandActive(player)) {
            return;
        }
        boolean overclocked = isOverclockedToolHandActive(player);
        boolean isLog = event.getState().is(BlockTags.LOGS);
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (overclocked && cap.getFeBuffer() >= 3) {
                cap.setFeBuffer(cap.getFeBuffer() - 3);
            }
            int targetAnim = isLog ? 2 : 1;
            cap.setToolHandAnimState(targetAnim);
            cap.setToolHandAnimTicks(8);
        });
        if (!isLog) {
            return;
        }

        int maxLogs = overclocked ? MAX_TREE_LOGS * 2 : MAX_TREE_LOGS;
        int maxHorizontalRadius = overclocked ? OVERCLOCKED_TREE_HORIZONTAL_RADIUS : MAX_TREE_HORIZONTAL_RADIUS;
        FELLING_IN_PROGRESS.set(true);
        try {
            fellConnectedLogs(serverLevel, event.getPos(), player, maxLogs, maxHorizontalRadius);
        } finally {
            FELLING_IN_PROGRESS.set(false);
        }
    }

    private static void fellConnectedLogs(ServerLevel level, BlockPos origin, Player player,
                                          int maxLogs, int maxHorizontalRadius) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        List<BlockPos> candidates = new ArrayList<>();
        visited.add(origin);

        boolean hasNaturalLeaf = hasAdjacentNaturalLeaf(level, origin);
        enqueueNeighborLogs(level, origin, origin, maxHorizontalRadius, queue, visited);

        while (!queue.isEmpty() && candidates.size() < maxLogs) {
            BlockPos pos = queue.poll();
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.LOGS)) {
                continue;
            }
            candidates.add(pos);
            if (!hasNaturalLeaf && hasAdjacentNaturalLeaf(level, pos)) {
                hasNaturalLeaf = true;
            }
            enqueueNeighborLogs(level, origin, pos, maxHorizontalRadius, queue, visited);
        }

        if (!hasNaturalLeaf) {
            return;
        }

        candidates.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
        for (BlockPos pos : candidates) {
            if (!level.getBlockState(pos).is(BlockTags.LOGS)) {
                continue;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.gameMode.destroyBlock(pos);
            } else {
                level.destroyBlock(pos, true, player);
            }
        }
    }

    private static boolean hasAdjacentNaturalLeaf(Level level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    BlockState state = level.getBlockState(center.offset(dx, dy, dz));
                    if (state.is(BlockTags.LEAVES)
                            && (!state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void enqueueNeighborLogs(Level level, BlockPos origin, BlockPos center,
                                            int maxHorizontalRadius, Queue<BlockPos> queue, Set<BlockPos> visited) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos next = center.offset(dx, dy, dz);
                    if (next.getY() < origin.getY() - MAX_TREE_BELOW_ORIGIN
                            || next.getY() > origin.getY() + MAX_TREE_ABOVE_ORIGIN
                            || Math.abs(next.getX() - origin.getX()) > maxHorizontalRadius
                            || Math.abs(next.getZ() - origin.getZ()) > maxHorizontalRadius) {
                        continue;
                    }
                    if (visited.add(next) && level.getBlockState(next).is(BlockTags.LOGS)) {
                        queue.add(next);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (!isToolHandActive(player)) {
            return;
        }
        ItemStack mainStack = player.getMainHandItem();
        if (mainStack.isEmpty()) {
            return;
        }
        if ((mainStack.isEdible() || mainStack.getUseDuration() > 0) && !player.isShiftKeyDown()) {
            return;
        }
        Item targetItem = mainStack.getItem();
        if (player.getCooldowns().isOnCooldown(targetItem)) {
            return;
        }

        if (player.level().isClientSide()) {
            if (!CreateIntegrationBridge.findSingleSlotRecipes(mainStack, player.level()).isEmpty()) {
                event.setCancellationResult(InteractionResult.CONSUME);
                event.setCanceled(true);
            }
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        int recipeIndex = cap != null ? cap.getToolHandRecipeIndex() : 0;
        boolean overclocked = isOverclockedToolHandActive(player);
        int batchCount = (overclocked && player.isShiftKeyDown()) ? Math.min(8, mainStack.getCount()) : 1;
        int processed = 0;

        for (int i = 0; i < batchCount; i++) {
            if (mainStack.isEmpty()) {
                break;
            }
            if (overclocked && cap != null && cap.getFeBuffer() < 4) {
                break;
            }
            List<ItemStack> results = CreateIntegrationBridge.processSingleSlotResults(mainStack, player.level(), recipeIndex);
            if (results.isEmpty()) {
                break;
            }
            if (!player.getAbilities().instabuild) {
                mainStack.shrink(1);
            }
            if (overclocked && cap != null) {
                cap.setFeBuffer(cap.getFeBuffer() - 4);
            }
            for (ItemStack out : results) {
                if (!out.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(out);
                }
            }
            processed++;
        }
        if (processed <= 0) {
            return;
        }
        player.getCooldowns().addCooldown(targetItem, overclocked ? 1 : 4);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.5f, 1.15f);
        if (cap != null) {
            cap.setToolHandAnimState(3);
            cap.setToolHandAnimTicks(10);
            cap.markDirty();
            if (player instanceof ServerPlayer serverPlayer) {
                ModNetwork.sendToTrackingAndSelf(serverPlayer,
                        new SyncBodyModificationPacket(serverPlayer.getId(), cap.serializeNBT()));
                cap.setDirty(false);
            }
        }
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }
}
