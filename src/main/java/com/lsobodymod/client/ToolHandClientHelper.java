package com.lsobodymod.client;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.tacz.TaczCompat;
import com.lsobodymod.logic.ToolHandHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Client-side helper for tracking offhand mechanical tool hand mining/working states,
 * maintaining a post-break grace window across {@code MultiPlayerGameMode.destroyDelay},
 * suppressing stray {@code MAIN_HAND} swings, and suppressing torso attack twist.
 */
public final class ToolHandClientHelper {
    private static final int MINING_GRACE_TICKS = 8;

    private static int miningGraceTicks = 0;
    private static boolean miningLogsMode = false;

    private ToolHandClientHelper() {
    }

    public static void clearMainHandSwing(Player player) {
        if (player != null && player.swinging && player.swingingArm == InteractionHand.MAIN_HAND) {
            player.swinging = false;
            player.swingTime = 0;
            player.attackAnim = 0.0F;
            player.oAttackAnim = 0.0F;
        }
    }

    public static void recordBlockAttack(Player player, boolean isLog) {
        miningGraceTicks = MINING_GRACE_TICKS;
        miningLogsMode = isLog;
        clearMainHandSwing(player);
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || TaczCompat.isHoldingGun(player) || !ToolHandHandler.isToolHandActive(player)) {
            miningGraceTicks = 0;
            miningLogsMode = false;
            return;
        }
        if (mc.gameMode != null && mc.gameMode.isDestroying()) {
            miningGraceTicks = MINING_GRACE_TICKS;
            if (mc.hitResult instanceof BlockHitResult bhr
                    && mc.hitResult.getType() == HitResult.Type.BLOCK
                    && mc.level != null
                    && !mc.level.isEmptyBlock(bhr.getBlockPos())) {
                miningLogsMode = mc.level.getBlockState(bhr.getBlockPos()).is(BlockTags.LOGS);
            }
            clearMainHandSwing(player);
        } else if (miningGraceTicks > 0) {
            miningGraceTicks--;
            clearMainHandSwing(player);
        }
    }

    public static void reset() {
        miningGraceTicks = 0;
        miningLogsMode = false;
    }

    public static boolean isMiningWithOffhandTool(Player player) {
        if (player == null || TaczCompat.isHoldingGun(player)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc.player == player
                && ToolHandHandler.isToolHandActive(player)
                && ((mc.gameMode != null && mc.gameMode.isDestroying()) || miningGraceTicks > 0);
    }

    /**
     * Returns {@code 2} (saw) when mining logs, {@code 1} (drill) when mining other blocks,
     * or {@code 0} when the local player is not actively mining with an offhand tool hand.
     */
    public static int getLocalMiningAnimCode(Player player) {
        if (!isMiningWithOffhandTool(player)) {
            return 0;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.hitResult instanceof BlockHitResult bhr
                && mc.hitResult.getType() == HitResult.Type.BLOCK
                && mc.level != null
                && !mc.level.isEmptyBlock(bhr.getBlockPos())) {
            return mc.level.getBlockState(bhr.getBlockPos()).is(BlockTags.LOGS) ? 2 : 1;
        }
        return miningLogsMode ? 2 : 1;
    }

    public static boolean shouldLockMainHandFirstPerson(Player player) {
        if (isMiningWithOffhandTool(player)) {
            return true;
        }
        if (player == null || TaczCompat.isHoldingGun(player)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != player || !ToolHandHandler.isToolHandActive(player)) {
            return false;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null
                && cap.getToolHandAnimTicks() > 0
                && cap.getToolHandAnimState() >= 1
                && cap.getToolHandAnimState() <= 4;
    }

    public static boolean shouldSuppressTorsoAttackAnim(Player player) {
        if (player == null || TaczCompat.isHoldingGun(player)) {
            return false;
        }
        if (isMiningWithOffhandTool(player)) {
            return true;
        }
        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        return cap != null
                && cap.getToolHandAnimTicks() > 0
                && cap.getToolHandAnimState() >= 1
                && cap.getToolHandAnimState() <= 4;
    }
}
