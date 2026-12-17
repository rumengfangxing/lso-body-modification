package com.lsobodymod.api;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.registry.ModTags;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe public API entry point for {@code lsobodymod}.
 * <p>
 * External mods (e.g. Fungal CoreMods, Biomancy extensions, or custom Create prosthetics addons)
 * register tracks, part behaviors, and cross-namespace GeckoLib render specs during
 * {@code FMLCommonSetupEvent} (or mod construction) via this facade.
 */
public final class BodyModApi {
    public static final ResourceLocation TRACK_NATIVE = new ResourceLocation(LSOBodyMod.MODID, "native");
    public static final ResourceLocation TRACK_MECHANICAL = new ResourceLocation(LSOBodyMod.MODID, "mechanical");
    public static final ResourceLocation TRACK_BIOMANCY = new ResourceLocation(LSOBodyMod.MODID, "biomancy");

    private static final Map<ResourceLocation, IBodyTrackDefinition> TRACKS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IBodyPartBehavior> PART_BEHAVIORS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IBodyPartRenderSpec> RENDER_SPECS = new ConcurrentHashMap<>();

    static {
        registerTrack(IBodyTrackDefinition.simple(
                TRACK_NATIVE,
                Component.translatable("track.lsobodymod.native"),
                0xFFD4B886,
                0xFF6BBF59,
                0xE626221D,
                false,
                false
        ));
        registerTrack(IBodyTrackDefinition.simple(
                TRACK_MECHANICAL,
                Component.translatable("track.lsobodymod.mechanical"),
                0xFFD49A3A,
                0xFF4CC9F0,
                0xE61A2029,
                true,
                false
        ));
        registerTrack(IBodyTrackDefinition.simple(
                TRACK_BIOMANCY,
                Component.translatable("track.lsobodymod.biomancy"),
                0xFFD94A5A,
                0xFFB5E48C,
                0xE626171C,
                false,
                true
        ));
    }

    private BodyModApi() {
    }

    public static void registerTrack(IBodyTrackDefinition track) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(track.getId(), "track.getId()");
        TRACKS.put(track.getId(), track);
    }

    @Nullable
    public static IBodyTrackDefinition getTrack(@Nullable ResourceLocation trackId) {
        return trackId != null ? TRACKS.get(trackId) : null;
    }

    public static Collection<IBodyTrackDefinition> getAllTracks() {
        return Collections.unmodifiableCollection(TRACKS.values());
    }

    public static void registerPartBehavior(ResourceLocation itemId, IBodyPartBehavior behavior) {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(behavior, "behavior");
        PART_BEHAVIORS.put(itemId, behavior);
    }

    @Nullable
    public static IBodyPartBehavior getPartBehavior(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return getPartBehavior(stack.getItem());
    }

    @Nullable
    public static IBodyPartBehavior getPartBehavior(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
        return key != null ? PART_BEHAVIORS.get(key) : null;
    }

    public static void registerRenderSpec(ResourceLocation itemId, IBodyPartRenderSpec spec) {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(spec, "spec");
        RENDER_SPECS.put(itemId, spec);
    }

    @Nullable
    public static IBodyPartRenderSpec getRenderSpec(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null ? RENDER_SPECS.get(key) : null;
    }

    /**
     * Resolves the visual/functional track definition for an item stack, checking registered
     * {@link IBodyPartBehavior} first and falling back to built-in item tags.
     */
    public static IBodyTrackDefinition resolveTrackForStack(@Nullable ItemStack stack, @Nullable LimbTrackType fallbackTrack) {
        IBodyPartBehavior behavior = getPartBehavior(stack);
        if (behavior != null) {
            IBodyTrackDefinition def = getTrack(behavior.getTrackId());
            if (def != null) {
                return def;
            }
        }
        if (stack != null && !stack.isEmpty()) {
            if (stack.is(ModTags.Items.PROSTHETICS_MECH) || stack.is(ModTags.Items.ORGANS_MECH) || stack.is(ModTags.Items.INTERFACES_MECHANICAL)) {
                return TRACKS.get(TRACK_MECHANICAL);
            }
            if (stack.is(ModTags.Items.PROSTHETICS_BIO) || stack.is(ModTags.Items.ORGANS_BIO) || stack.is(ModTags.Items.INTERFACES_BIONIC)) {
                return TRACKS.get(TRACK_BIOMANCY);
            }
        }
        if (fallbackTrack == LimbTrackType.MECH_PROSTHETIC) {
            return TRACKS.get(TRACK_MECHANICAL);
        }
        if (fallbackTrack == LimbTrackType.BIO_PROSTHETIC) {
            return TRACKS.get(TRACK_BIOMANCY);
        }
        return TRACKS.get(TRACK_NATIVE);
    }

    /**
     * Aggregates all active {@link BodyCapability} flags provided across a player's installed limbs,
     * shoulder/organ mounts, and third-party {@link IBodyPartBehavior} modules.
     */
    public static Set<BodyCapability> collectCapabilities(@Nullable Player player, @Nullable IBodyModificationCapability cap) {
        EnumSet<BodyCapability> caps = EnumSet.noneOf(BodyCapability.class);
        caps.add(BodyCapability.SELF_SURGERY_ACCESS);
        if (cap == null) {
            caps.add(BodyCapability.FINE_MANIPULATION);
            caps.add(BodyCapability.LOCOMOTION_SUPPORT);
            return caps;
        }

        // Check hands for native/dexterous FINE_MANIPULATION and API-provided capabilities
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            LimbState state = cap.getLimbState(slot);
            if (state.isAmputated()) {
                continue;
            }
            if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC && state.getStructuralDurability() <= 0.0f) {
                continue;
            }
            if (slot.isHand()) {
                ProstheticSlot parentArm = slot == ProstheticSlot.LEFT_HAND ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
                LimbState arm = cap.getLimbState(parentArm);
                if (!arm.isAmputated() && (arm.getTrackType() != LimbTrackType.MECH_PROSTHETIC || arm.getStructuralDurability() > 0.0f)) {
                    ItemStack handStack = state.getProstheticStack();
                    if (handStack.isEmpty() || !handStack.is(ModTags.Items.PROSTHETICS_ALIEN_HAND)) {
                        caps.add(BodyCapability.FINE_MANIPULATION);
                    } else {
                        caps.add(slot == ProstheticSlot.RIGHT_HAND ? BodyCapability.COMBAT_HAND_MAIN : BodyCapability.COMBAT_HAND_OFF);
                    }
                }
            }
            ItemStack stack = state.getProstheticStack();
            if (!stack.isEmpty()) {
                if (stack.is(ModTags.Items.PROVIDES_FINE_MANIPULATION)) {
                    caps.add(BodyCapability.FINE_MANIPULATION);
                }
                IBodyPartBehavior behavior = getPartBehavior(stack);
                if (behavior != null) {
                    caps.addAll(behavior.getProvidedCapabilities(player, cap, slot, null, stack));
                }
            }
        }

        // Check active organs/interfaces (e.g. shoulder auxiliary servo arm, neural tendril, or external API modules)
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasOrgan() || !mount.isActive()) {
                continue;
            }
            ItemStack organ = mount.getOrganStack();
            if (organ.is(ModTags.Items.ORGANS_MECH) && !PowerAndCoreLogic.isOrganPowered(cap, slot)) {
                continue;
            }
            if (organ.is(ModTags.Items.PROVIDES_FINE_MANIPULATION)) {
                caps.add(BodyCapability.FINE_MANIPULATION);
            }
            IBodyPartBehavior behavior = getPartBehavior(organ);
            if (behavior != null) {
                caps.addAll(behavior.getProvidedCapabilities(player, cap, null, slot, organ));
            }
        }

        return caps;
    }

    /**
     * Returns true if the player has at least one active source of fine manipulation
     * (a dexterous hand, a shoulder auxiliary servo arm, a neural tendril, or an API-registered module).
     */
    public static boolean hasFineManipulation(@Nullable Player player, @Nullable IBodyModificationCapability cap) {
        return collectCapabilities(player, cap).contains(BodyCapability.FINE_MANIPULATION);
    }

    /**
     * Returns true if the player has an active auxiliary fine-manipulation organ/module
     * (such as a shoulder servo arm or neural tendril) independent of their hand slots.
     */
    public static boolean hasAuxiliaryFineManipulation(@Nullable Player player, @Nullable IBodyModificationCapability cap) {
        if (cap == null) {
            return false;
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasOrgan() || !mount.isActive()) {
                continue;
            }
            ItemStack organ = mount.getOrganStack();
            if (organ.is(ModTags.Items.ORGANS_MECH) && !PowerAndCoreLogic.isOrganPowered(cap, slot)) {
                continue;
            }
            if (organ.is(ModTags.Items.PROVIDES_FINE_MANIPULATION)) {
                return true;
            }
            IBodyPartBehavior behavior = getPartBehavior(organ);
            if (behavior != null && behavior.getProvidedCapabilities(player, cap, null, slot, organ)
                    .contains(BodyCapability.FINE_MANIPULATION)) {
                return true;
            }
        }
        return false;
    }
}
