package com.lsobodymod.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Mutable state of a single {@link ProstheticSlot} on a player.
 */
public class LimbState {
    public static final float DEFAULT_NATIVE_STABILITY = 100.0f;

    private LimbTrackType trackType;
    private ItemStack prostheticStack;
    private float stability;
    private float structuralDurability;
    private float maxStructuralDurability;
    private float energy;
    private float maxEnergy;
    private boolean amputated;

    public LimbState() {
        resetToNative();
    }

    public void resetToNative() {
        this.trackType = LimbTrackType.NATIVE_FLESH;
        this.prostheticStack = ItemStack.EMPTY;
        this.stability = DEFAULT_NATIVE_STABILITY;
        this.structuralDurability = 0.0f;
        this.maxStructuralDurability = 0.0f;
        this.energy = 0.0f;
        this.maxEnergy = 0.0f;
        this.amputated = false;
    }

    public LimbTrackType getTrackType() {
        return trackType;
    }

    public void setTrackType(LimbTrackType trackType) {
        this.trackType = trackType != null ? trackType : LimbTrackType.NATIVE_FLESH;
        this.amputated = this.trackType == LimbTrackType.AMPUTATED;
    }

    public ItemStack getProstheticStack() {
        return prostheticStack;
    }

    public void setProstheticStack(ItemStack prostheticStack) {
        this.prostheticStack = prostheticStack != null ? prostheticStack.copy() : ItemStack.EMPTY;
    }

    public float getStability() {
        return stability;
    }

    public void setStability(float stability) {
        this.stability = Math.max(0.0f, Math.min(100.0f, sanitizeFinite(stability)));
    }

    public float getStructuralDurability() {
        return structuralDurability;
    }

    public void setStructuralDurability(float structuralDurability) {
        if (this.maxStructuralDurability <= 0.0f) {
            this.structuralDurability = 0.0f;
            return;
        }
        this.structuralDurability = Math.max(0.0f,
                Math.min(this.maxStructuralDurability, sanitizeFinite(structuralDurability)));
    }

    public float getMaxStructuralDurability() {
        return maxStructuralDurability;
    }

    public void setMaxStructuralDurability(float maxStructuralDurability) {
        this.maxStructuralDurability = Math.max(0.0f, sanitizeFinite(maxStructuralDurability));
        if (this.structuralDurability > this.maxStructuralDurability) {
            this.structuralDurability = this.maxStructuralDurability;
        }
    }

    public float getEnergy() {
        return energy;
    }

    public void setEnergy(float energy) {
        if (this.maxEnergy <= 0.0f) {
            this.energy = 0.0f;
            return;
        }
        this.energy = Math.max(0.0f, Math.min(this.maxEnergy, sanitizeFinite(energy)));
    }

    public float getMaxEnergy() {
        return maxEnergy;
    }

    public void setMaxEnergy(float maxEnergy) {
        this.maxEnergy = Math.max(0.0f, sanitizeFinite(maxEnergy));
        if (this.energy > this.maxEnergy) {
            this.energy = this.maxEnergy;
        }
    }

    private static float sanitizeFinite(float value) {
        return (Float.isNaN(value) || Float.isInfinite(value)) ? 0.0f : value;
    }

    public boolean isAmputated() {
        return amputated || trackType == LimbTrackType.AMPUTATED;
    }

    public void setAmputated(boolean amputated) {
        this.amputated = amputated;
        if (amputated) {
            this.trackType = LimbTrackType.AMPUTATED;
            this.prostheticStack = ItemStack.EMPTY;
        } else if (this.trackType == LimbTrackType.AMPUTATED) {
            this.trackType = LimbTrackType.NATIVE_FLESH;
        }
    }

    public void copyFrom(LimbState other) {
        if (other == null) {
            return;
        }
        this.trackType = other.trackType;
        this.prostheticStack = other.prostheticStack.copy();
        this.stability = other.stability;
        this.maxStructuralDurability = other.maxStructuralDurability;
        this.structuralDurability = other.structuralDurability;
        this.maxEnergy = other.maxEnergy;
        this.energy = other.energy;
        this.amputated = other.amputated;
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putString("TrackType", trackType.name());
        if (!prostheticStack.isEmpty()) {
            tag.put("ProstheticStack", prostheticStack.save(new CompoundTag()));
        }
        tag.putFloat("Stability", stability);
        tag.putFloat("MaxStructuralDurability", maxStructuralDurability);
        tag.putFloat("StructuralDurability", structuralDurability);
        tag.putFloat("MaxEnergy", maxEnergy);
        tag.putFloat("Energy", energy);
        tag.putBoolean("Amputated", amputated);
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            resetToNative();
            return;
        }
        try {
            this.trackType = tag.contains("TrackType")
                    ? LimbTrackType.valueOf(tag.getString("TrackType"))
                    : LimbTrackType.NATIVE_FLESH;
        } catch (IllegalArgumentException e) {
            this.trackType = LimbTrackType.NATIVE_FLESH;
        }
        this.prostheticStack = tag.contains("ProstheticStack")
                ? ItemStack.of(tag.getCompound("ProstheticStack"))
                : ItemStack.EMPTY;
        setStability(tag.contains("Stability") ? tag.getFloat("Stability") : DEFAULT_NATIVE_STABILITY);
        setMaxStructuralDurability(tag.getFloat("MaxStructuralDurability"));
        setStructuralDurability(tag.getFloat("StructuralDurability"));
        setMaxEnergy(tag.getFloat("MaxEnergy"));
        setEnergy(tag.getFloat("Energy"));
        this.amputated = tag.getBoolean("Amputated") || this.trackType == LimbTrackType.AMPUTATED;
        if (this.amputated) {
            this.trackType = LimbTrackType.AMPUTATED;
            this.prostheticStack = ItemStack.EMPTY;
        } else if (this.trackType == LimbTrackType.NATIVE_FLESH) {
            this.prostheticStack = ItemStack.EMPTY;
        }
    }
}
