package com.lsobodymod.api;

/**
 * Lateral side for paired limbs and bilateral organ slots.
 */
public enum LimbSide {
    LEFT,
    RIGHT;

    public LimbSide opposite() {
        return this == LEFT ? RIGHT : LEFT;
    }
}
