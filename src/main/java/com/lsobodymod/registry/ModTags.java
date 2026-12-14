package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * Item tags for prosthetics, organ interfaces, organs, anatomical slots, and capabilities.
 */
public final class ModTags {
    private ModTags() {
    }

    public static final class Items {
        private Items() {
        }

        // Interfaces
        public static final TagKey<Item> INTERFACES_BIONIC = tag("interfaces/bionic");
        public static final TagKey<Item> INTERFACES_MECHANICAL = tag("interfaces/mechanical");

        // Prosthetics
        public static final TagKey<Item> NATIVE_LIMBS = tag("prosthetics/native");
        public static final TagKey<Item> PROSTHETICS_BIO = tag("prosthetics/bio");
        public static final TagKey<Item> PROSTHETICS_MECH = tag("prosthetics/mech");
        public static final TagKey<Item> PROSTHETIC_SLOT_ARM = tag("prosthetics/slot/arm");
        public static final TagKey<Item> PROSTHETIC_SLOT_HAND = tag("prosthetics/slot/hand");
        public static final TagKey<Item> PROSTHETIC_SLOT_LEG = tag("prosthetics/slot/leg");
        public static final TagKey<Item> PROSTHETIC_SLOT_FOOT = tag("prosthetics/slot/foot");
        /**
         * Alien / non-dexterous combat hand prosthetics.
         */
        public static final TagKey<Item> PROSTHETICS_ALIEN_HAND = tag("prosthetics/alien_hand");
        public static final TagKey<Item> MECH_TOOL_HANDS = tag("prosthetics/mech_tool_hands");
        public static final TagKey<Item> CRAFTED_PROSTHETICS = tag("prosthetics/crafted");
        public static final TagKey<Item> NO_INTERFACE_ARM = tag("prosthetics/no_interface_arm");

        // Capability-granting tags
        /**
         * Prosthetics or shoulder/torso organs (e.g. shoulder auxiliary servo arm, neural tendril)
         * that grant {@link com.lsobodymod.api.BodyCapability#FINE_MANIPULATION}.
         */
        public static final TagKey<Item> PROVIDES_FINE_MANIPULATION = tag("capabilities/fine_manipulation");

        // Organs (nature)
        public static final TagKey<Item> ORGANS_BIO = tag("organs/bio");
        public static final TagKey<Item> ORGANS_MECH = tag("organs/mech");
        public static final TagKey<Item> MECH_CORES_ENTRY = tag("organs/mech_cores/entry");
        public static final TagKey<Item> MECH_CORES_ADVANCED = tag("organs/mech_cores/advanced");
        public static final TagKey<Item> MECH_CORES_ENDGAME = tag("organs/mech_cores/endgame");

        // Organs (anatomical slots)
        public static final TagKey<Item> ORGAN_SLOT_EYE = tag("organs/slot/eye");
        public static final TagKey<Item> ORGAN_SLOT_EAR = tag("organs/slot/ear");
        public static final TagKey<Item> ORGAN_SLOT_SHOULDER = tag("organs/slot/shoulder");
        public static final TagKey<Item> ORGAN_SLOT_FOREARM = tag("organs/slot/forearm");
        public static final TagKey<Item> ORGAN_SLOT_CHEST = tag("organs/slot/chest");
        public static final TagKey<Item> ORGAN_SLOT_ABDOMEN = tag("organs/slot/abdomen");
        public static final TagKey<Item> ORGAN_SLOT_BACK = tag("organs/slot/back");
        public static final TagKey<Item> ORGAN_CORE_PRIMARY = tag("organs/slot/core/primary");
        public static final TagKey<Item> ORGAN_CORE_SECONDARY = tag("organs/slot/core/secondary");
        public static final TagKey<Item> BIO_STABILIZERS = tag("bio_stabilizers");
        public static final TagKey<Item> BIOMANCY_NUTRIENTS = tag("biomancy_nutrients");

        private static TagKey<Item> tag(String path) {
            return ItemTags.create(new ResourceLocation(LSOBodyMod.MODID, path));
        }
    }
}
