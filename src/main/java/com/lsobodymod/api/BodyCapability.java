package com.lsobodymod.api;

/**
 * Functional capabilities provided by native limbs, prosthetics, shoulder/organ modules,
 * or third-party {@link IBodyPartBehavior} registrations.
 */
public enum BodyCapability {
    /**
     * Enables fine hand manipulation (wielding standard tools, weapons, firearms, shields,
     * placing blocks, and normal hand eating). Provided by native hands, dexterous prosthetics,
     * shoulder auxiliary servo arms, shoulder neural tendrils, or external API modules.
     */
    FINE_MANIPULATION,

    /**
     * Enables upright bipedal or alternative locomotion without forced crawling.
     */
    LOCOMOTION_SUPPORT,

    /**
     * Non-dexterous combat/alien hand capability on the primary/main side.
     */
    COMBAT_HAND_MAIN,

    /**
     * Non-dexterous combat/alien hand capability on the offhand side.
     */
    COMBAT_HAND_OFF,

    /**
     * Grants self-surgery access even when standard hands are unavailable.
     */
    SELF_SURGERY_ACCESS,

    /**
     * Marks a biological part or organ that integrates with Biomancy nutrient/flesh mechanics.
     */
    BIOMANCY_COMPATIBLE
}
