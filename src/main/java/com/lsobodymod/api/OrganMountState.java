package com.lsobodymod.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Mutable state of an {@link InterfaceSlot}, holding its installed interface,
 * mounted organ, local energy buffer, and active flag.
 */
public class OrganMountState {
    public static final float DEFAULT_LOCAL_STABILITY = 100.0f;

    private ItemStack interfaceStack;
    private ItemStack organStack;
    private float localEnergy;
    private float maxLocalEnergy;
    private float localStability;
    private boolean active;

    public OrganMountState() {
        clear();
    }

    public void clear() {
        this.interfaceStack = ItemStack.EMPTY;
        this.organStack = ItemStack.EMPTY;
        this.localEnergy = 0.0f;
        this.maxLocalEnergy = 0.0f;
        this.localStability = DEFAULT_LOCAL_STABILITY;
        this.active = false;
    }

    public boolean hasInterface() {
        return !interfaceStack.isEmpty();
    }

    public boolean hasOrgan() {
        return !organStack.isEmpty();
    }

    public ItemStack getInterfaceStack() {
        return interfaceStack;
    }

    public void setInterfaceStack(ItemStack interfaceStack) {
        this.interfaceStack = interfaceStack != null ? interfaceStack.copy() : ItemStack.EMPTY;
        if (this.interfaceStack.isEmpty()) {
            this.organStack = ItemStack.EMPTY;
            this.active = false;
        }
    }

    public ItemStack getOrganStack() {
        return organStack;
    }

    public void setOrganStack(ItemStack organStack) {
        this.organStack = organStack != null ? organStack.copy() : ItemStack.EMPTY;
        if (this.organStack.isEmpty()) {
            this.active = false;
        }
    }

    public float getLocalEnergy() {
        return localEnergy;
    }

    public void setLocalEnergy(float localEnergy) {
        if (this.maxLocalEnergy <= 0.0f) {
            this.localEnergy = 0.0f;
            return;
        }
        this.localEnergy = Math.max(0.0f, Math.min(this.maxLocalEnergy, sanitizeFinite(localEnergy)));
    }

    public float getMaxLocalEnergy() {
        return maxLocalEnergy;
    }

    public void setMaxLocalEnergy(float maxLocalEnergy) {
        this.maxLocalEnergy = Math.max(0.0f, sanitizeFinite(maxLocalEnergy));
        if (this.localEnergy > this.maxLocalEnergy) {
            this.localEnergy = this.maxLocalEnergy;
        }
    }

    public float getLocalStability() {
        return localStability;
    }

    public void setLocalStability(float localStability) {
        this.localStability = Math.max(0.0f, Math.min(100.0f, sanitizeFinite(localStability)));
    }

    private static float sanitizeFinite(float value) {
        return (Float.isNaN(value) || Float.isInfinite(value)) ? 0.0f : value;
    }

    public boolean isActive() {
        return active && hasInterface() && hasOrgan();
    }

    public void setActive(boolean active) {
        this.active = active && hasInterface() && hasOrgan();
    }

    public void copyFrom(OrganMountState other) {
        if (other == null) {
            return;
        }
        this.interfaceStack = other.interfaceStack.copy();
        this.organStack = other.organStack.copy();
        this.maxLocalEnergy = other.maxLocalEnergy;
        this.localEnergy = other.localEnergy;
        this.localStability = other.localStability;
        this.active = other.active;
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        if (!interfaceStack.isEmpty()) {
            tag.put("InterfaceStack", interfaceStack.save(new CompoundTag()));
        }
        if (!organStack.isEmpty()) {
            tag.put("OrganStack", organStack.save(new CompoundTag()));
        }
        tag.putFloat("MaxLocalEnergy", maxLocalEnergy);
        tag.putFloat("LocalEnergy", localEnergy);
        tag.putFloat("LocalStability", localStability);
        tag.putBoolean("Active", active);
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            clear();
            return;
        }
        this.interfaceStack = tag.contains("InterfaceStack")
                ? ItemStack.of(tag.getCompound("InterfaceStack"))
                : ItemStack.EMPTY;
        this.organStack = hasInterface() && tag.contains("OrganStack")
                ? ItemStack.of(tag.getCompound("OrganStack"))
                : ItemStack.EMPTY;
        setMaxLocalEnergy(tag.getFloat("MaxLocalEnergy"));
        setLocalEnergy(tag.getFloat("LocalEnergy"));
        setLocalStability(tag.contains("LocalStability") ? tag.getFloat("LocalStability") : DEFAULT_LOCAL_STABILITY);
        this.active = tag.getBoolean("Active") && hasInterface() && hasOrgan();
    }
}
