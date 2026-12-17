package com.lsobodymod.logic;

import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.api.IBodyTrackDefinition;
import com.lsobodymod.api.InterfaceNature;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationCapability;
import com.lsobodymod.registry.ModTags;
import net.minecraft.world.item.ItemStack;

/**
 * Pure compatibility validation rules for prosthetics, organ interfaces, and organs.
 * <p>
 * Refactored: removes the old "must keep at least 1 dexterous hand" hard lock so players can
 * freely equip dual alien/special hands, strip both hands, or strip all 4 limbs, while fine
 * manipulation capability is resolved dynamically via {@link BodyModApi#hasFineManipulation}.
 */
public final class SlotCompatibilityValidator {
    private SlotCompatibilityValidator() {
    }

    /**
     * Checks whether a prosthetic item can be installed into {@code slot}.
     * Supports built-in native/bio/mech tags as well as {@link BodyModApi}-registered parts.
     */
    public static boolean canInstallProsthetic(IBodyModificationCapability cap, ProstheticSlot slot, ItemStack stack) {
        if (cap == null || slot == null || stack == null || stack.isEmpty()) {
            return false;
        }
        LimbState targetState = cap.getLimbState(slot);
        if (targetState.getTrackType() != LimbTrackType.AMPUTATED) {
            return false;
        }
        if (slot.isHand()) {
            ProstheticSlot parentArm = slot.getSide() == LimbSide.LEFT
                    ? ProstheticSlot.LEFT_ARM
                    : ProstheticSlot.RIGHT_ARM;
            if (cap.getLimbState(parentArm).isAmputated()) {
                return false;
            }
        } else if (slot.isFoot()) {
            ProstheticSlot parentLeg = slot.getSide() == LimbSide.LEFT
                    ? ProstheticSlot.LEFT_LEG
                    : ProstheticSlot.RIGHT_LEG;
            if (cap.getLimbState(parentLeg).isAmputated()) {
                return false;
            }
        }

        // Allow API-registered prosthetics (e.g. Fungal CoreMod limbs) to validate directly
        IBodyPartBehavior apiBehavior = BodyModApi.getPartBehavior(stack);
        if (apiBehavior != null && apiBehavior.canInstallInProstheticSlot(cap, slot, stack)) {
            return true;
        }

        boolean isNative = stack.is(ModTags.Items.NATIVE_LIMBS);
        boolean isBio = stack.is(ModTags.Items.PROSTHETICS_BIO);
        boolean isMech = stack.is(ModTags.Items.PROSTHETICS_MECH);
        if (!isNative && !isBio && !isMech) {
            return false;
        }
        if (!matchesProstheticSlotTag(slot, stack)) {
            return false;
        }

        // Mechanical arms cannot be installed if shoulder or forearm still has a bionic interface.
        // Arms with NO_INTERFACE_ARM cannot be installed if shoulder or forearm still has any interface.
        if (slot.isArm() && (isMech || stack.is(ModTags.Items.NO_INTERFACE_ARM))) {
            boolean rejectAllInterfaces = stack.is(ModTags.Items.NO_INTERFACE_ARM);
            for (InterfaceSlot interfaceSlot : InterfaceSlot.values()) {
                if (interfaceSlot.parentArmSlot() == slot) {
                    OrganMountState mount = cap.getOrganMount(interfaceSlot);
                    if (mount.hasInterface()) {
                        if (rejectAllInterfaces) {
                            return false;
                        }
                        if (BodyModificationCapability.resolveInterfaceNature(mount.getInterfaceStack()) == InterfaceNature.BIONIC) {
                            return false;
                        }
                    }
                }
            }
        }

        // Dual alien hands are now fully permitted — no opposite-hand dexterity restriction!
        return true;
    }

    private static boolean matchesProstheticSlotTag(ProstheticSlot slot, ItemStack stack) {
        if (slot.isArm()) {
            return stack.is(ModTags.Items.PROSTHETIC_SLOT_ARM);
        }
        if (slot.isHand()) {
            return stack.is(ModTags.Items.PROSTHETIC_SLOT_HAND);
        }
        if (slot.isLeg()) {
            return stack.is(ModTags.Items.PROSTHETIC_SLOT_LEG);
        }
        if (slot.isFoot()) {
            return stack.is(ModTags.Items.PROSTHETIC_SLOT_FOOT);
        }
        return false;
    }

    /**
     * Checks whether the player can strip/amputate the given prosthetic or native limb slot.
     * Any non-amputated limb/hand/arm/leg/foot can now be stripped freely (no 1-hand lock).
     */
    public static boolean canStripProsthetic(IBodyModificationCapability cap, ProstheticSlot slot) {
        if (cap == null || slot == null) {
            return false;
        }
        return !cap.getLimbState(slot).isAmputated();
    }

    /**
     * Returns true if the given hand slot and its parent arm are present and not occupied by an alien/non-dexterous hand.
     */
    public static boolean isHandDexterous(IBodyModificationCapability cap, ProstheticSlot handSlot) {
        if (cap == null || handSlot == null || !handSlot.isHand()) {
            return false;
        }
        ProstheticSlot parentArm = handSlot.getSide() == LimbSide.LEFT
                ? ProstheticSlot.LEFT_ARM
                : ProstheticSlot.RIGHT_ARM;
        if (cap.getLimbState(parentArm).isAmputated()) {
            return false;
        }
        LimbState state = cap.getLimbState(handSlot);
        if (state.isAmputated()) {
            return false;
        }
        ItemStack equipped = state.getProstheticStack();
        return equipped.isEmpty() || !equipped.is(ModTags.Items.PROSTHETICS_ALIEN_HAND);
    }

    /**
     * Checks whether an organ interface can be installed into {@code slot}.
     * Mechanical prosthetic arms reject bionic interfaces; amputated arms cannot host interfaces.
     */
    public static boolean canInstallInterface(IBodyModificationCapability cap, InterfaceSlot slot, ItemStack interfaceStack) {
        if (cap == null || slot == null || interfaceStack == null || interfaceStack.isEmpty()) {
            return false;
        }
        InterfaceNature nature = BodyModificationCapability.resolveInterfaceNature(interfaceStack);
        if (nature == null) {
            return false;
        }

        ProstheticSlot parentArm = slot.parentArmSlot();
        if (parentArm != null) {
            LimbState armState = cap.getLimbState(parentArm);
            if (armState.isAmputated()) {
                return false;
            }
            if (armState.getTrackType() == LimbTrackType.MECH_PROSTHETIC && nature == InterfaceNature.BIONIC) {
                return false;
            }
            ItemStack armStack = armState.getProstheticStack();
            if (!armStack.isEmpty() && armStack.is(ModTags.Items.NO_INTERFACE_ARM)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Checks whether an organ can be mounted into {@code slot}.
     * Supports built-in mech/bio organs as well as {@link BodyModApi}-registered external organs.
     */
    public static boolean canInstallOrgan(IBodyModificationCapability cap, InterfaceSlot slot, ItemStack organStack) {
        if (cap == null || slot == null || organStack == null || organStack.isEmpty()) {
            return false;
        }

        OrganMountState mount = cap.getOrganMount(slot);
        if (!mount.hasInterface()) {
            return false;
        }
        ProstheticSlot parentArm = slot.parentArmSlot();
        if (parentArm != null) {
            LimbState armState = cap.getLimbState(parentArm);
            if (armState.isAmputated()) {
                return false;
            }
            ItemStack armStack = armState.getProstheticStack();
            if (!armStack.isEmpty() && armStack.is(ModTags.Items.NO_INTERFACE_ARM)) {
                return false;
            }
        }
        InterfaceNature nature = BodyModificationCapability.resolveInterfaceNature(mount.getInterfaceStack());
        if (nature == null) {
            return false;
        }

        boolean isBioOrgan = organStack.is(ModTags.Items.ORGANS_BIO);
        boolean isMechOrgan = organStack.is(ModTags.Items.ORGANS_MECH);

        // Check API-registered organ behavior first, while STILL enforcing InterfaceNature & uniqueness below
        IBodyPartBehavior apiBehavior = BodyModApi.getPartBehavior(organStack);
        boolean apiApproved = false;
        if (apiBehavior != null) {
            if (!apiBehavior.canInstallInInterfaceSlot(cap, slot, organStack)) {
                return false;
            }
            IBodyTrackDefinition trackDef = BodyModApi.getTrack(apiBehavior.getTrackId());
            if (trackDef != null && trackDef.requiresPurification()
                    && (!organStack.hasTag() || !organStack.getTag().getBoolean("lsobodymod_purified"))) {
                return false;
            }
            boolean apiIsMech = trackDef != null && trackDef.requiresWrenchToStrip();
            if (nature == InterfaceNature.MECHANICAL && !apiIsMech) {
                return false;
            }
            if (nature == InterfaceNature.BIONIC && apiIsMech) {
                return false;
            }
            isMechOrgan = apiIsMech;
            isBioOrgan = !apiIsMech;
            apiApproved = true;
        }

        if (!apiApproved) {
            if (!isBioOrgan && !isMechOrgan) {
                return false;
            }
            if (isBioOrgan && organStack.getItem() instanceof com.lsobodymod.item.BioOrganItem
                    && (!organStack.hasTag() || !organStack.getTag().getBoolean("lsobodymod_purified"))) {
                return false;
            }
            if (nature == InterfaceNature.MECHANICAL && !isMechOrgan) {
                return false;
            }
            if (nature == InterfaceNature.MECHANICAL && isBioOrgan) {
                return false;
            }
            if (nature == InterfaceNature.BIONIC && !isBioOrgan) {
                return false;
            }

            boolean slotMatch = organStack.is(slot.getAnatomicalTag())
                    || (slot.isPrimaryCoreSlot() && organStack.is(ModTags.Items.ORGAN_CORE_PRIMARY))
                    || (slot.isSecondaryCoreSlot() && organStack.is(ModTags.Items.ORGAN_CORE_SECONDARY));
            if (!slotMatch) {
                return false;
            }
        }

        boolean isPairedSymmetricMech = isMechOrgan
                && !organStack.is(ModTags.Items.ORGAN_CORE_PRIMARY)
                && !organStack.is(ModTags.Items.ORGAN_CORE_SECONDARY)
                && isPairedSlot(slot);

        for (InterfaceSlot otherSlot : InterfaceSlot.values()) {
            if (otherSlot == slot) {
                continue;
            }
            if (isPairedSymmetricMech && isOppositePairedSlot(slot, otherSlot)) {
                continue;
            }
            ItemStack existing = cap.getOrganMount(otherSlot).getOrganStack();
            if (!existing.isEmpty() && existing.getItem() == organStack.getItem()) {
                return false;
            }
        }

        return true;
    }

    private static boolean isPairedSlot(InterfaceSlot slot) {
        return slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.RIGHT_SHOULDER
                || slot == InterfaceSlot.LEFT_FOREARM || slot == InterfaceSlot.RIGHT_FOREARM
                || slot == InterfaceSlot.LEFT_ABDOMEN || slot == InterfaceSlot.RIGHT_ABDOMEN;
    }

    private static boolean isOppositePairedSlot(InterfaceSlot a, InterfaceSlot b) {
        return (a == InterfaceSlot.LEFT_SHOULDER && b == InterfaceSlot.RIGHT_SHOULDER)
                || (a == InterfaceSlot.RIGHT_SHOULDER && b == InterfaceSlot.LEFT_SHOULDER)
                || (a == InterfaceSlot.LEFT_FOREARM && b == InterfaceSlot.RIGHT_FOREARM)
                || (a == InterfaceSlot.RIGHT_FOREARM && b == InterfaceSlot.LEFT_FOREARM)
                || (a == InterfaceSlot.LEFT_ABDOMEN && b == InterfaceSlot.RIGHT_ABDOMEN)
                || (a == InterfaceSlot.RIGHT_ABDOMEN && b == InterfaceSlot.LEFT_ABDOMEN);
    }
}
