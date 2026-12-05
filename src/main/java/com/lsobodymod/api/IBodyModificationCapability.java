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
 *     <li>Extensible {@link InterfaceSlot} organ & interface mounts</li>
 *     <li>Combat-lock timestamp and sync dirty tracking</li>
 * </ul>
 */
public interface IBodyModificationCapability {

    // --- LSO BodyPartEnum star-mark (★) & native/aggregate track queries ---

    Set<BodyPartEnum> getStarMarkedParts();

    boolean isStarMarked(BodyPartEnum part);

    /**
     * Marks or unmarks a {@link BodyPartEnum} with ★ protection.
     * Respects {@link #getMaxStarMarks()} when adding a new mark.
     *
     * @return true if the operation succeeded (or state already matched)
     */
    boolean setStarMarked(BodyPartEnum part, boolean marked);

    void clearStarMarks();

    int getMaxStarMarks();

    void setMaxStarMarks(int maxStarMarks);

    /**
     * Resolves the effective {@link LimbTrackType} for an LSO {@link BodyPartEnum}.
     * For {@code HEAD} and {@code CHEST}, returns {@link LimbTrackType#NATIVE_FLESH}.
     * For limbs, resolves from the primary prosthetic slot (arm/leg/foot).
     */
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

    // --- Combat lock ---

    long getCombatLockUntilGameTime();

    void setCombatLockUntilGameTime(long gameTime);

    default boolean isInCombatLock(long currentGameTime) {
        return currentGameTime < getCombatLockUntilGameTime();
    }

    // --- Saved main arm (for alien hand offhand lock) ---

    HumanoidArm getSavedMainArm();

    void setSavedMainArm(HumanoidArm arm);

    boolean isMainArmForced();

    void setMainArmForced(boolean forced);

    // --- Visual overlay preferences ---

    boolean isShowAmputatedOverlay();

    void setShowAmputatedOverlay(boolean show);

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

    /** Decrements toolHandAnimTicks by 1 locally without triggering a full network NBT sync. */
    void decrementToolHandAnimTicksSilent();

    long getLastWrenchRepairTick();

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
