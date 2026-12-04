package com.lsobodymod.compat.biomass;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe registry for the active {@link IBiomassBridge} implementation.
 * Allows a future fungal CoreMod refactor to swap implementations without touching mod logic.
 */
public final class BiomassBridgeRegistry {
    private static final AtomicReference<IBiomassBridge> BRIDGE =
            new AtomicReference<>(new KubeJSPersistentDataBiomassBridge());

    private BiomassBridgeRegistry() {
    }

    public static void setBridge(IBiomassBridge bridge) {
        BRIDGE.set(Objects.requireNonNull(bridge, "IBiomassBridge cannot be null"));
    }

    public static IBiomassBridge get() {
        return BRIDGE.get();
    }
}
