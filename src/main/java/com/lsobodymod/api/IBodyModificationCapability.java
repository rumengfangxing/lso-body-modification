package com.lsobodymod.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.HumanoidArm;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import java.util.Map;
import java.util.Set;

/**
 * Player capability storing body modification state:
 * <ul>
 *     <li>LSO {@link BodyPartEnum} star-mark (★) absorption protection slots</li>
 *     <li>8 {@link ProstheticSlot} limb states</li>
 *     <li>Extensible {@link InterfaceSlot} organ &amp; interface mounts</li>
 *     <li>Relative combat-lock &amp; repair cooldown ticks (dimension-safe)</li>
 *     <li>Per-slot vanity visibility preferences and sync dirty tracking</li>
 * </ul>
 */
public interface IBodyModificationCapability {

    // --- LSO BodyPartEnum star-mark (★) & native/aggregate track queries ---

    Set<BodyPartEnum> getStarMarkedParts();

    boolean isStarMarked(BodyPartEnum part);

    boolean setStarMarked(BodyPartEnum part, boolean marked);

    void clearStarMarks();

    int getMaxStarMarks();

    void setMaxStarMarks(int maxStarMarks);

    LimbTrackType getBodyPartTrack(BodyPartEnum part);

    // --- Prosthetic slots (8) ---

    LimbState getLimbState(ProstheticSlot slot);

    void setLimbState(ProstheticSlot slot, LimbState state);

    Map<ProstheticSlot, LimbState> getAllLimbStates();

    // --- Interface & organ slots ---

    OrganMountState getOrganMount(InterfaceSlot slot);

    void setOrganMount(InterfaceSlot slot, OrganMountState state);

    Map<InterfaceSlot, OrganMountState> getAllOrganMounts();

    SlotContext getSlotContext(InterfaceSlot slot);

    // --- Combat lock (relative countdown ticks — immune to client/server clock skew & dimension changes) ---

    int getCombatLockTicks();

    void setCombatLockTicks(int ticks);

    /** Decrements relative cooldown ticks silently on tick without forcing full NBT broadcast. */
    void decrementCooldownTicksSilent();

    /**
     * Backwards-compatible check. Ignores absolute {@code currentGameTime} and checks relative
     * {@link #getCombatLockTicks()} so cross-dimension / client clock skew can never false-lock stripping.
     */
    default boolean isInCombatLock(long currentGameTime) {
        return getCombatLockTicks() > 0;
    }

    default boolean isInCombatLock() {
        return getCombatLockTicks() > 0;
    }

    /** Legacy accessor retained for compatibility; prefer {@link #getCombatLockTicks()}. */
    long getCombatLockUntilGameTime();

    /** Legacy mutator retained for compatibility; prefer {@link #setCombatLockTicks(int)}. */
    void setCombatLockUntilGameTime(long gameTime);

    // --- Saved main arm (for alien hand offhand lock) ---

    HumanoidArm getSavedMainArm();

    void setSavedMainArm(HumanoidArm arm);

    boolean isMainArmForced();

    void setMainArmForced(boolean forced);

    // --- Visual overlay & vanity preferences ---

    boolean isShowAmputatedOverlay();

    void setShowAmputatedOverlay(boolean show);

    Set<ProstheticSlot> getHiddenVanitySlots();

    boolean isSlotVanityHidden(ProstheticSlot slot);

    void setSlotVanityHidden(ProstheticSlot slot, boolean hidden);

    // --- Mechanical / Create / Skill buffers & state ---

    float getAirBuffer();

    void setAirBuffer(float airBuffer);

    float getMaxAirBuffer();

    void setMaxAirBuffer(float maxAirBuffer);

    int getFeBuffer();

    void setFeBuffer(int feBuffer);

    int getMaxFeBuffer();

    void setMaxFeBuffer(int maxFeBuffer);

    CompoundTag getAbdomenFluidTag();

    void setAbdomenFluidTag(CompoundTag fluidTag);

    int getFuelBurnTicks();

    void setFuelBurnTicks(int fuelBurnTicks);

    int getToolHandRecipeIndex();

    void setToolHandRecipeIndex(int toolHandRecipeIndex);

    boolean isBuffToggleActive();

    void setBuffToggleActive(boolean buffToggleActive);

    int getActiveSkillCooldownTicks();

    void setActiveSkillCooldownTicks(int cooldownTicks);

    int getToolHandAnimState();

    void setToolHandAnimState(int animState);

    int getToolHandAnimTicks();

    void setToolHandAnimTicks(int animTicks);

    void decrementToolHandAnimTicksSilent();

    int getWrenchRepairCooldownTicks();

    void setWrenchRepairCooldownTicks(int ticks);

    /** Legacy accessor retained for compatibility; prefer {@link #getWrenchRepairCooldownTicks()}. */
    long getLastWrenchRepairTick();

    /** Legacy mutator retained for compatibility; prefer {@link #setWrenchRepairCooldownTicks(int)}. */
    void setLastWrenchRepairTick(long gameTime);

    // --- Sync & serialization ---

    boolean isDirty();

    void setDirty(boolean dirty);

    default void markDirty() {
        setDirty(true);
    }

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag nbt);

    void copyFrom(IBodyModificationCapability other);
}
