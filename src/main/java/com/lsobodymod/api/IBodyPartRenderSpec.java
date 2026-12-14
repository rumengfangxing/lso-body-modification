package com.lsobodymod.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Data-driven / API-registered GeckoLib 3D rendering specification for a body part or organ.
 * Allows external mods to supply cross-namespace geo models, textures, glowmasks, and animations
 * cleanly without touching {@code lsobodymod} rendering internals.
 */
public record IBodyPartRenderSpec(
        ResourceLocation geoModel,
        ResourceLocation texture,
        @Nullable ResourceLocation glowmaskTexture,
        @Nullable ResourceLocation animationFile,
        boolean supportsVanityHide
) {
    public static IBodyPartRenderSpec of(ResourceLocation geoModel,
                                         ResourceLocation texture,
                                         @Nullable ResourceLocation glowmaskTexture,
                                         @Nullable ResourceLocation animationFile) {
        return new IBodyPartRenderSpec(geoModel, texture, glowmaskTexture, animationFile, true);
    }
}
