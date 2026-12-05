package com.lsobodymod.client;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-local Friend-or-Foe entity silhouette outline helper for {@code tactical_scanner_visor}.
 * Renders outlines strictly on the local client with zero server-side {@code GLOWING} leaks.
 */
@OnlyIn(Dist.CLIENT)
public final class TacticalVisorClientHelper {
    public static final int COLOR_HOSTILE = 0xFF3B30;
    public static final int COLOR_FRIENDLY = 0x2EE6A6;
    public static final int COLOR_NEUTRAL = 0xFFD166;

    private TacticalVisorClientHelper() {
    }

    public static boolean shouldHighlight(Entity entity) {
        return getHighlightColor(entity) >= 0;
    }

    /**
     * Returns an RGB outline color (&ge; 0) if {@code entity} should be outlined for the local player,
     * or {@code -1} if not highlighted.
     */
    public static int getHighlightColor(Entity entity) {
        if (!(entity instanceof LivingEntity target) || !target.isAlive()) {
            return -1;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer localPlayer = mc.player;
        if (localPlayer == null || target == localPlayer || !localPlayer.isAlive()) {
            return -1;
        }
        if (target.isInvisibleTo(localPlayer)) {
            return -1;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(localPlayer).resolve().orElse(null);
        if (cap == null || cap.getFeBuffer() <= 0) {
            return -1;
        }
        OrganMountState eye = cap.getOrganMount(InterfaceSlot.EYE);
        if (!eye.isActive() || !eye.getOrganStack().is(ModItems.TACTICAL_SCANNER_VISOR.get())) {
            return -1;
        }

        double maxRange = 28.0 + 14.0 * GrowthFormulaHelper.getModDepthFactor(cap);
        if (target.distanceToSqr(localPlayer) > maxRange * maxRange) {
            return -1;
        }

        if (target instanceof Enemy) {
            return COLOR_HOSTILE;
        }
        if (localPlayer.isAlliedTo(target)
                || target instanceof Player
                || (target instanceof OwnableEntity own && localPlayer.getUUID().equals(own.getOwnerUUID()))) {
            return COLOR_FRIENDLY;
        }
        if (cap.isBuffToggleActive()) {
            return COLOR_NEUTRAL;
        }
        return -1;
    }
}
