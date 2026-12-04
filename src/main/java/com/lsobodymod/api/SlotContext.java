package com.lsobodymod.api;

/**
 * Runtime context for an {@link InterfaceSlot}, combining its interface nature,
 * underlying limb track type, and core efficiency multiplier.
 */
public record SlotContext(
        InterfaceSlot slot,
        InterfaceNature interfaceNature,
        LimbTrackType limbTrackType,
        float coreEfficiency
) {
    public static SlotContext of(InterfaceSlot slot, InterfaceNature interfaceNature, LimbTrackType limbTrackType) {
        return new SlotContext(slot, interfaceNature, limbTrackType, slot.getCoreEfficiency());
    }

    public boolean hasInterface() {
        return interfaceNature != null;
    }

    public boolean isCoreSlot() {
        return coreEfficiency > 0.0f;
    }
}
