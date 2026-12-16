package com.lsobodymod.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Defines a body-modification track (e.g., {@code lsobodymod:mechanical},
 * {@code lsobodymod:biomancy}, or an external mod track such as {@code fib_mod:fungal}),
 * including GUI/HUD theme styling and surgical metadata.
 */
public interface IBodyTrackDefinition {

    ResourceLocation getId();

    Component getDisplayName();

    /** Primary accent ARGB color for headers, borders, and HUD bars. */
    int getPrimaryColorArgb();

    /** Secondary highlight ARGB color for active badges and gauges. */
    int getAccentColorArgb();

    /** Dark panel background tint ARGB for track-adaptive GUI styling. */
    int getPanelBgArgb();

    /** Whether mechanical wrench tooling is required to strip parts belonging to this track. */
    default boolean requiresWrenchToStrip() {
        return false;
    }

    /** Whether raw organs in this track require purification before installation. */
    default boolean requiresPurification() {
        return false;
    }

    /** Whether parts in this track consume mechanical power (used by HUD & power-bus checks). */
    default boolean usesMechanicalPower() {
        return requiresWrenchToStrip();
    }

    /** Whether parts in this track use biological stability / nutrient metabolism (used by HUD checks). */
    default boolean usesBiologicalStability() {
        return requiresPurification();
    }

    static IBodyTrackDefinition simple(ResourceLocation id,
                                       Component displayName,
                                       int primaryColorArgb,
                                       int accentColorArgb,
                                       int panelBgArgb,
                                       boolean requiresWrenchToStrip,
                                       boolean requiresPurification) {
        return new SimpleTrackDefinition(
                id, displayName, primaryColorArgb, accentColorArgb, panelBgArgb,
                requiresWrenchToStrip, requiresPurification
        );
    }

    record SimpleTrackDefinition(
            ResourceLocation id,
            Component displayName,
            int primaryColorArgb,
            int accentColorArgb,
            int panelBgArgb,
            boolean requiresWrenchToStrip,
            boolean requiresPurification
    ) implements IBodyTrackDefinition {
        @Override
        public ResourceLocation getId() {
            return id;
        }

        @Override
        public Component getDisplayName() {
            return displayName;
        }

        @Override
        public int getPrimaryColorArgb() {
            return primaryColorArgb;
        }

        @Override
        public int getAccentColorArgb() {
            return accentColorArgb;
        }

        @Override
        public int getPanelBgArgb() {
            return panelBgArgb;
        }

        @Override
        public boolean requiresWrenchToStrip() {
            return requiresWrenchToStrip;
        }

        @Override
        public boolean requiresPurification() {
            return requiresPurification;
        }
    }
}
