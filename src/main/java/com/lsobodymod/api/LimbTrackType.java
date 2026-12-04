package com.lsobodymod.api;

/**
 * Biological/mechanical track state of a player's limb.
 */
public enum LimbTrackType {
    NATIVE_FLESH,
    BIO_PROSTHETIC,
    MECH_PROSTHETIC,
    AMPUTATED;

    public boolean isProsthetic() {
        return this == BIO_PROSTHETIC || this == MECH_PROSTHETIC;
    }

    public boolean isBiological() {
        return this == NATIVE_FLESH || this == BIO_PROSTHETIC;
    }

    public boolean isMechanical() {
        return this == MECH_PROSTHETIC;
    }
}
