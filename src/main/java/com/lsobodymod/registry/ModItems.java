package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.item.AlienClawHandItem;
import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.item.BioProstheticItem;
import com.lsobodymod.item.BioStabilizerSerumItem;
import com.lsobodymod.item.BionicInterfaceItem;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.item.ConductionMechArmItem;
import com.lsobodymod.item.CopperFluidSacItem;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.item.CrusherSawClawItem;
import com.lsobodymod.item.ElectricCoreItem;
import com.lsobodymod.item.EngineeringEyeItem;
import com.lsobodymod.item.FurnaceCoreItem;
import com.lsobodymod.item.HighPressureAirTankItem;
import com.lsobodymod.item.MechCoreItem;
import com.lsobodymod.item.MechInterfaceItem;
import com.lsobodymod.item.MechLowerLimbItem;
import com.lsobodymod.item.MechOrganItem;
import com.lsobodymod.item.OverclockedToolHandItem;
import com.lsobodymod.item.PileBunkerFistItem;
import com.lsobodymod.item.PneumaticCoreItem;
import com.lsobodymod.item.PneumaticGrenadeHandItem;
import com.lsobodymod.item.RailgunArcClawItem;
import com.lsobodymod.item.ShoulderExhaustVentItem;
import com.lsobodymod.item.TacticalScannerVisorItem;
import com.lsobodymod.item.TelescopicMechHandItem;
import com.lsobodymod.item.ToolHandItem;
import com.lsobodymod.item.WaterjetNozzleItem;
import net.minecraft.ChatFormatting;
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

    public static final RegistryObject<Item> BOUND_HEAVY_FIST = LSOBodyMod.ITEMS.register(
            "bound_heavy_fist",
            () -> new BoundAlienHandItem(new Item.Properties().stacksTo(1).fireResistant())
    );

    public static final RegistryObject<Item> BOUND_SAW_CLEAVER = LSOBodyMod.ITEMS.register(
            "bound_saw_cleaver",
            () -> new BoundAlienHandItem(new Item.Properties().stacksTo(1).fireResistant())
    );

    public static final RegistryObject<Item> BOUND_MECH_TOOL = LSOBodyMod.ITEMS.register(
            "bound_mech_tool",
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

    // Advanced-tier mechanical items (Sprint B Batch 1: high-tier interface, cores, conduction arms, tanks)
    public static final RegistryObject<Item> MECH_INTERFACE_SOCKET = LSOBodyMod.ITEMS.register(
            "mech_interface_socket",
            () -> new MechInterfaceItem(new Item.Properties().stacksTo(1), "tooltip.lsobodymod.mech_interface_socket")
    );

    public static final RegistryObject<Item> FURNACE_CORE = LSOBodyMod.ITEMS.register(
            "furnace_core",
            () -> new FurnaceCoreItem(new Item.Properties().stacksTo(1), 2, false, 240.0f)
    );

    public static final RegistryObject<Item> SIDE_FURNACE_CORE = LSOBodyMod.ITEMS.register(
            "side_furnace_core",
            () -> new FurnaceCoreItem(new Item.Properties().stacksTo(1), 2, true, 160.0f)
    );

    public static final RegistryObject<Item> PNEUMATIC_CORE = LSOBodyMod.ITEMS.register(
            "pneumatic_core",
            () -> new PneumaticCoreItem(new Item.Properties().stacksTo(1), 2, 180.0f)
    );

    public static final RegistryObject<Item> ANDESITE_MECH_ARM = LSOBodyMod.ITEMS.register(
            "andesite_mech_arm",
            () -> new ConductionMechArmItem(
                    new Item.Properties().stacksTo(1),
                    180.0f, 0.40f, 0.30f, 2.0f, 1.0f, 0.0f, 1.05f,
                    "tooltip.lsobodymod.andesite_mech_arm"
            )
    );

    public static final RegistryObject<Item> BRASS_MECH_ARM = LSOBodyMod.ITEMS.register(
            "brass_mech_arm",
            () -> new ConductionMechArmItem(
                    new Item.Properties().stacksTo(1),
                    240.0f, 0.55f, 0.35f, 3.0f, 1.5f, 0.12f, 1.30f,
                    "tooltip.lsobodymod.brass_mech_arm"
            )
    );

    public static final RegistryObject<Item> HIGH_PRESSURE_AIR_TANK = LSOBodyMod.ITEMS.register(
            "high_pressure_air_tank",
            () -> new HighPressureAirTankItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> COPPER_FLUID_SAC = LSOBodyMod.ITEMS.register(
            "copper_fluid_sac",
            () -> new CopperFluidSacItem(new Item.Properties().stacksTo(1))
    );

    // Advanced-tier mechanical items (Sprint B Batch 2: lower limbs & shoulder/forearm/back/abdomen organs)
    public static final RegistryObject<Item> PNEUMATIC_LEAP_LEG = LSOBodyMod.ITEMS.register(
            "pneumatic_leap_leg",
            () -> new MechLowerLimbItem(
                    new Item.Properties().stacksTo(1),
                    210.0f, 0.45f, 0.35f, 2.0f, 1.0f,
                    "tooltip.lsobodymod.pneumatic_leap_leg"
            )
    );

    public static final RegistryObject<Item> ANCHORED_HEAVY_FOOT = LSOBodyMod.ITEMS.register(
            "anchored_heavy_foot",
            () -> new MechLowerLimbItem(
                    new Item.Properties().stacksTo(1),
                    260.0f, 0.55f, 0.40f, 2.5f, 1.2f,
                    "tooltip.lsobodymod.anchored_heavy_foot"
            )
    );

    public static final RegistryObject<Item> FLUID_TURBINE_FOOT = LSOBodyMod.ITEMS.register(
            "fluid_turbine_foot",
            () -> new MechLowerLimbItem(
                    new Item.Properties().stacksTo(1),
                    200.0f, 0.45f, 0.30f, 1.5f, 0.8f,
                    "tooltip.lsobodymod.fluid_turbine_foot"
            )
    );

    public static final RegistryObject<Item> SHEAR_BUFFER_PIN = LSOBodyMod.ITEMS.register(
            "shear_buffer_pin",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.shear_buffer_pin",
                    ChatFormatting.YELLOW,
                    false
            )
    );

    public static final RegistryObject<Item> SHOULDER_EXHAUST_VENT = LSOBodyMod.ITEMS.register(
            "shoulder_exhaust_vent",
            () -> new ShoulderExhaustVentItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> MECH_SHOULDER_AUX_ARM = LSOBodyMod.ITEMS.register(
            "mech_shoulder_aux_arm",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.mech_shoulder_aux_arm",
                    ChatFormatting.AQUA,
                    false
            )
    );

    public static final RegistryObject<Item> SHOULDER_RIVET_GUN = LSOBodyMod.ITEMS.register(
            "shoulder_rivet_gun",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.shoulder_rivet_gun",
                    ChatFormatting.GOLD,
                    false
            )
    );

    public static final RegistryObject<Item> FLYWHEEL_ACCUMULATOR = LSOBodyMod.ITEMS.register(
            "flywheel_accumulator",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.flywheel_accumulator",
                    ChatFormatting.GOLD,
                    true
            )
    );

    public static final RegistryObject<Item> SLAG_SPITTER_SAC = LSOBodyMod.ITEMS.register(
            "slag_spitter_sac",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.slag_spitter_sac",
                    ChatFormatting.RED,
                    false
            )
    );

    public static final RegistryObject<Item> WATERJET_NOZZLE = LSOBodyMod.ITEMS.register(
            "waterjet_nozzle",
            () -> new WaterjetNozzleItem(new Item.Properties().stacksTo(1))
    );

    // Advanced-tier mechanical items (Sprint B Batch 3: upper-limb dexterous & heavy alien hands)
    public static final RegistryObject<Item> TELESCOPIC_MECH_HAND = LSOBodyMod.ITEMS.register(
            "telescopic_mech_hand",
            () -> new TelescopicMechHandItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> PILE_BUNKER_FIST = LSOBodyMod.ITEMS.register(
            "pile_bunker_fist",
            () -> new PileBunkerFistItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> CRUSHER_SAW_CLAW = LSOBodyMod.ITEMS.register(
            "crusher_saw_claw",
            () -> new CrusherSawClawItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> PNEUMATIC_GRENADE_HAND = LSOBodyMod.ITEMS.register(
            "pneumatic_grenade_hand",
            () -> new PneumaticGrenadeHandItem(new Item.Properties().stacksTo(1))
    );

    // Endgame electric & Goety soul-electric items (Sprint C, 8 items)
    public static final RegistryObject<Item> ELECTRIC_DRIVE_CORE = LSOBodyMod.ITEMS.register(
            "electric_drive_core",
            () -> new ElectricCoreItem(
                    new Item.Properties().stacksTo(1), 3, false, 20000,
                    "tooltip.lsobodymod.electric_drive_core"
            )
    );

    public static final RegistryObject<Item> SOUL_ELECTRIC_SUB_CORE = LSOBodyMod.ITEMS.register(
            "soul_electric_sub_core",
            () -> new ElectricCoreItem(
                    new Item.Properties().stacksTo(1), 3, true, 10000,
                    "tooltip.lsobodymod.soul_electric_sub_core"
            )
    );

    public static final RegistryObject<Item> OVERCLOCKED_TOOL_HAND = LSOBodyMod.ITEMS.register(
            "overclocked_tool_hand",
            () -> new OverclockedToolHandItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> RAILGUN_ARC_CLAW = LSOBodyMod.ITEMS.register(
            "railgun_arc_claw",
            () -> new RailgunArcClawItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> ELECTRIC_EXOSKELETON_LEG = LSOBodyMod.ITEMS.register(
            "electric_exoskeleton_leg",
            () -> new MechLowerLimbItem(
                    new Item.Properties().stacksTo(1),
                    270.0f, 0.55f, 0.40f, 3.0f, 1.4f,
                    "tooltip.lsobodymod.electric_exoskeleton_leg"
            )
    );

    public static final RegistryObject<Item> FOREARM_TESLA_COIL = LSOBodyMod.ITEMS.register(
            "forearm_tesla_coil",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.forearm_tesla_coil",
                    ChatFormatting.AQUA,
                    false
            )
    );

    public static final RegistryObject<Item> SOUL_OVERLOAD_CAPACITOR = LSOBodyMod.ITEMS.register(
            "soul_overload_capacitor",
            () -> new MechOrganItem(
                    new Item.Properties().stacksTo(1),
                    "tooltip.lsobodymod.soul_overload_capacitor",
                    ChatFormatting.LIGHT_PURPLE,
                    false
            )
    );

    public static final RegistryObject<Item> TACTICAL_SCANNER_VISOR = LSOBodyMod.ITEMS.register(
            "tactical_scanner_visor",
            () -> new TacticalScannerVisorItem(new Item.Properties().stacksTo(1))
    );

    // Biological Modification Line (Base prosthetics, bionic interface, anti-rejection serum, & 11 organ prototypes)
    public static final RegistryObject<Item> BIO_SHOULDER_AUX_TENDRIL = LSOBodyMod.ITEMS.register(
            "bio_shoulder_aux_tendril",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override
                public void appendHoverText(net.minecraft.world.item.ItemStack stack,
                                            @javax.annotation.Nullable net.minecraft.world.level.Level level,
                                            java.util.List<net.minecraft.network.chat.Component> tooltip,
                                            net.minecraft.world.item.TooltipFlag flag) {
                    tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.lsobodymod.bio_shoulder_aux_tendril")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
    );

    public static final RegistryObject<Item> BIONIC_INTERFACE_NODE = LSOBodyMod.ITEMS.register(
            "bionic_interface_node",
            () -> new BionicInterfaceItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> BIO_STABILIZER_SERUM = LSOBodyMod.ITEMS.register(
            "bio_stabilizer_serum",
            () -> new BioStabilizerSerumItem(new Item.Properties().stacksTo(16))
    );

    public static final RegistryObject<Item> BIO_PROSTHETIC_ARM = LSOBodyMod.ITEMS.register(
            "bio_prosthetic_arm",
            () -> new BioProstheticItem(
                    new Item.Properties().stacksTo(1),
                    BioProstheticItem.LimbRole.ARM,
                    "tooltip.lsobodymod.bio_prosthetic_arm"
            )
    );

    public static final RegistryObject<Item> BIO_PROSTHETIC_HAND = LSOBodyMod.ITEMS.register(
            "bio_prosthetic_hand",
            () -> new BioProstheticItem(
                    new Item.Properties().stacksTo(1),
                    BioProstheticItem.LimbRole.DEXTEROUS_HAND,
                    "tooltip.lsobodymod.bio_prosthetic_hand"
            )
    );

    public static final RegistryObject<Item> BIO_PROSTHETIC_LEG = LSOBodyMod.ITEMS.register(
            "bio_prosthetic_leg",
            () -> new BioProstheticItem(
                    new Item.Properties().stacksTo(1),
                    BioProstheticItem.LimbRole.LEG,
                    "tooltip.lsobodymod.bio_prosthetic_leg"
            )
    );

    public static final RegistryObject<Item> BIO_PROSTHETIC_FOOT = LSOBodyMod.ITEMS.register(
            "bio_prosthetic_foot",
            () -> new BioProstheticItem(
                    new Item.Properties().stacksTo(1),
                    BioProstheticItem.LimbRole.FOOT,
                    "tooltip.lsobodymod.bio_prosthetic_foot"
            )
    );

    public static final RegistryObject<Item> ALIEN_CLAW_HAND = LSOBodyMod.ITEMS.register(
            "alien_claw_hand",
            () -> new AlienClawHandItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> INFECTION_CORE = LSOBodyMod.ITEMS.register(
            "infection_core",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.INFECTION_CORE)
    );

    public static final RegistryObject<Item> CALCIFIED_CORE = LSOBodyMod.ITEMS.register(
            "calcified_core",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.CALCIFIED_CORE)
    );

    public static final RegistryObject<Item> FLESH_CORE = LSOBodyMod.ITEMS.register(
            "flesh_core",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.FLESH_CORE)
    );

    public static final RegistryObject<Item> BONE_CLAW = LSOBodyMod.ITEMS.register(
            "bone_claw",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.BONE_CLAW)
    );

    public static final RegistryObject<Item> HOOK_SCYTHE = LSOBodyMod.ITEMS.register(
            "hook_scythe",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.HOOK_SCYTHE)
    );

    public static final RegistryObject<Item> VENOM_GLAND = LSOBodyMod.ITEMS.register(
            "venom_gland",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.VENOM_GLAND)
    );

    public static final RegistryObject<Item> BIOMASS_CANNON = LSOBodyMod.ITEMS.register(
            "biomass_cannon",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.BIOMASS_CANNON)
    );

    public static final RegistryObject<Item> ABYSSAL_MAW = LSOBodyMod.ITEMS.register(
            "abyssal_maw",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.ABYSSAL_MAW)
    );

    public static final RegistryObject<Item> BROOD_POUCH = LSOBodyMod.ITEMS.register(
            "brood_pouch",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.BROOD_POUCH)
    );

    public static final RegistryObject<Item> FUNGAL_SAC = LSOBodyMod.ITEMS.register(
            "fungal_sac",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.FUNGAL_SAC)
    );

    public static final RegistryObject<Item> MARTYRS_PROOF = LSOBodyMod.ITEMS.register(
            "martyrs_proof",
            () -> new BioOrganItem(new Item.Properties().stacksTo(1), BioOrganItem.BioOrganType.MARTYRS_PROOF)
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
