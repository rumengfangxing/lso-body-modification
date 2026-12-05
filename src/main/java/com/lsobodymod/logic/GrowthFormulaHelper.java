package com.lsobodymod.logic;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 4D normalized growth formulas for prosthetic durability and damage scaling:
 * modification depth ({@code G_mod}), surplus stress ({@code R_stress}),
 * player max health ({@code G_hp}), and attack damage ({@code G_atk}).
 */
public final class GrowthFormulaHelper {
    private static final double STRESS_LOG_SCALE = 64.0;
    private static final double STRESS_LOG_DENOM = Math.log1p(1024.0 / STRESS_LOG_SCALE);

    private GrowthFormulaHelper() {
    }

    /**
     * Normalized modification depth {@code G_mod in [0, 1]} based on installed prosthetics
     * and active mounted organs.
     */
    public static float getModDepthFactor(IBodyModificationCapability cap) {
        if (cap == null) {
            return 0.0f;
        }
        int modifiedLimbs = 0;
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState state = cap.getLimbState(slot);
            LimbTrackType track = state.getTrackType();
            if (track == LimbTrackType.BIO_PROSTHETIC || track == LimbTrackType.MECH_PROSTHETIC) {
                modifiedLimbs++;
            }
        }
        int activeOrgans = 0;
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            if (cap.getOrganMount(slot).isActive()) {
                activeOrgans++;
            }
        }
        int totalSlots = ProstheticSlot.values().length + InterfaceSlot.values().length;
        if (totalSlots <= 0) {
            return 0.0f;
        }
        return clamp01((modifiedLimbs + activeOrgans) / (float) totalSlots);
    }

    /**
     * Logarithmic surplus stress factor {@code R_stress in [0, 1]} from available vs upkeep SU.
     */
    public static float getSurplusStressFactor(float availableSU, float upkeepSU) {
        float safeAvailable = sanitizeNonNegative(availableSU);
        float safeUpkeep = sanitizeNonNegative(upkeepSU);
        float surplus = safeAvailable - safeUpkeep;
        if (surplus <= 0.0f || safeAvailable <= 0.0f) {
            return 0.0f;
        }
        double ratio = Math.log1p(surplus / STRESS_LOG_SCALE) / STRESS_LOG_DENOM;
        if (!Double.isFinite(ratio)) {
            return 0.0f;
        }
        return clamp01((float) ratio);
    }

    /**
     * Computes scaled maximum structural durability for a prosthetic using {@code G_mod} and {@code G_hp}.
     */
    public static float computeMaxDurability(float baseDurability,
                                             float kMod,
                                             float kHp,
                                             IBodyModificationCapability cap,
                                             Player player) {
        float safeBase = Math.max(1.0f, sanitizeNonNegative(baseDurability));
        float safeKMod = clampFinite(kMod, -2.0f, 10.0f);
        float safeKHp = clampFinite(kHp, -2.0f, 10.0f);

        float gMod = getModDepthFactor(cap);
        float maxHp = player != null ? sanitizeNonNegative(player.getMaxHealth()) : 20.0f;
        float gHp = clamp01((maxHp - 20.0f) / 40.0f);
        float multiplier = Math.max(0.1f, 1.0f + safeKMod * gMod + safeKHp * gHp);
        float result = safeBase * multiplier;
        return Float.isFinite(result) ? Math.max(1.0f, result) : safeBase;
    }

    /**
     * Computes effective combat/tool damage scaling using {@code G_mod}, {@code G_atk}, and {@code R_stress}.
     */
    public static float computeEffectiveDamage(float baseDmg,
                                               float kAtk,
                                               float kStress,
                                               IBodyModificationCapability cap,
                                               Player player,
                                               float availableSU,
                                               float upkeepSU) {
        float safeBase = sanitizeNonNegative(baseDmg);
        float safeKAtk = clampFinite(kAtk, -2.0f, 10.0f);
        float safeKStress = clampFinite(kStress, -2.0f, 10.0f);

        float gMod = getModDepthFactor(cap);
        float rStress = getSurplusStressFactor(availableSU, upkeepSU);
        double rawAtk = player != null ? player.getAttributeValue(Attributes.ATTACK_DAMAGE) : 1.0;
        float safeAtk = Double.isFinite(rawAtk) ? (float) rawAtk : 1.0f;
        float gAtk = clamp01((safeAtk - 1.0f) / 20.0f);
        float multiplier = Math.max(0.0f, 1.0f + safeKAtk * (0.5f * gMod + 0.5f * gAtk) + safeKStress * rStress);
        float result = safeBase * multiplier;
        return Float.isFinite(result) ? Math.max(0.0f, result) : safeBase;
    }

    /**
     * Computes dynamically scaled buffer/tank/energy capacity using {@code G_mod} and {@code R_stress}.
     */
    public static float computeScaledCapacity(float baseCap,
                                              float kMod,
                                              float kStress,
                                              IBodyModificationCapability cap,
                                              float availableSU,
                                              float upkeepSU) {
        float safeBase = sanitizeNonNegative(baseCap);
        if (safeBase <= 0.0f) {
            return 0.0f;
        }
        float safeKMod = clampFinite(kMod, -0.8f, 10.0f);
        float safeKStress = clampFinite(kStress, -0.8f, 10.0f);
        float gMod = getModDepthFactor(cap);
        float rStress = getSurplusStressFactor(availableSU, upkeepSU);
        float multiplier = Math.max(0.2f, 1.0f + safeKMod * gMod + safeKStress * rStress);
        float result = safeBase * multiplier;
        return Float.isFinite(result) ? Math.max(0.0f, result) : safeBase;
    }

    /**
     * Computes dynamically scaled auxiliary effect magnitude (thermal delta, shield ratio, oxygen restore, thrust, etc.)
     * using {@code G_mod} and {@code R_stress}.
     */
    public static float computeScaledEffect(float baseVal,
                                            float kMod,
                                            float kStress,
                                            IBodyModificationCapability cap,
                                            float availableSU,
                                            float upkeepSU) {
        return computeScaledCapacity(baseVal, kMod, kStress, cap, availableSU, upkeepSU);
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value) || value <= 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, value);
    }

    private static float sanitizeNonNegative(float value) {
        return Float.isFinite(value) && value > 0.0f ? value : 0.0f;
    }

    private static float clampFinite(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return 0.0f;
        }
        return Math.max(min, Math.min(max, value));
    }
}
