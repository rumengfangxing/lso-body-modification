package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.item.EngineeringEyeItem;
import com.lsobodymod.item.MechCoreItem;
import com.lsobodymod.item.MechInterfaceItem;
import com.lsobodymod.item.ToolHandItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry definitions for LSO Body Modification items.
 * Uses {@link LSOBodyMod#ITEMS} which is registered to the mod event bus during mod construction.
 */
public final class ModItems {
    private ModItems() {
    }

    public static final RegistryObject<Item> BOUND_ALIEN_HAND = LSOBodyMod.ITEMS.register(
            "bound_alien_hand",
            () -> new BoundAlienHandItem(new Item.Properties().stacksTo(1).fireResistant())
    );

    public static final RegistryObject<Item> NATIVE_ARM = LSOBodyMod.ITEMS.register(
            "native_arm",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> NATIVE_HAND = LSOBodyMod.ITEMS.register(
            "native_hand",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> NATIVE_LEG = LSOBodyMod.ITEMS.register(
            "native_leg",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> NATIVE_FOOT = LSOBodyMod.ITEMS.register(
            "native_foot",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    // Entry-tier mechanical items (Sprint A)
    public static final RegistryObject<Item> MECH_PUPPET_CORE = LSOBodyMod.ITEMS.register(
            "mech_puppet_core",
            () -> new MechCoreItem(new Item.Properties().stacksTo(1), 1)
    );

    public static final RegistryObject<Item> SILK_TENDON_INTERFACE = LSOBodyMod.ITEMS.register(
            "silk_tendon_interface",
            () -> new MechInterfaceItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> CRAFTED_PROSTHETIC_ARM = LSOBodyMod.ITEMS.register(
            "crafted_prosthetic_arm",
            () -> new CraftedProstheticItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> CRAFTED_PROSTHETIC_HAND = LSOBodyMod.ITEMS.register(
            "crafted_prosthetic_hand",
            () -> new CraftedProstheticItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> CRAFTED_PROSTHETIC_LEG = LSOBodyMod.ITEMS.register(
            "crafted_prosthetic_leg",
            () -> new CraftedProstheticItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> CRAFTED_PROSTHETIC_FOOT = LSOBodyMod.ITEMS.register(
            "crafted_prosthetic_foot",
            () -> new CraftedProstheticItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> MECH_DRIVE_SHAFT_ARM = LSOBodyMod.ITEMS.register(
            "mech_drive_shaft_arm",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> MECH_TOOL_HAND = LSOBodyMod.ITEMS.register(
            "mech_tool_hand",
            () -> new ToolHandItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> MECH_EYE_VISOR = LSOBodyMod.ITEMS.register(
            "mech_eye_visor",
            () -> new EngineeringEyeItem(new Item.Properties().stacksTo(1))
    );

    // Placeholder / test items for prosthetics, organ interfaces, and organs
    public static final RegistryObject<Item> TEST_BIO_PROSTHETIC = LSOBodyMod.ITEMS.register(
            "test_bio_prosthetic",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_MECH_PROSTHETIC = LSOBodyMod.ITEMS.register(
            "test_mech_prosthetic",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_ALIEN_HAND = LSOBodyMod.ITEMS.register(
            "test_alien_hand",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_BIONIC_INTERFACE = LSOBodyMod.ITEMS.register(
            "test_bionic_interface",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_MECH_INTERFACE = LSOBodyMod.ITEMS.register(
            "test_mech_interface",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_BIO_ORGAN = LSOBodyMod.ITEMS.register(
            "test_bio_organ",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> TEST_MECH_ORGAN = LSOBodyMod.ITEMS.register(
            "test_mech_organ",
            () -> new Item(new Item.Properties().stacksTo(1))
    );

    /**
     * Ensures static item registrations are class-loaded before registry events fire.
     */
    public static void init() {
    }
}
