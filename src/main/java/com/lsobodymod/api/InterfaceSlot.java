package com.lsobodymod.api;

import com.lsobodymod.registry.ModTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import java.util.Locale;

/**
 * Extensible anatomical slots for organ interfaces and mounted organs.
 */
public enum InterfaceSlot implements StringRepresentable {
    EYE(BodyPartEnum.HEAD, null, ModTags.Items.ORGAN_SLOT_EYE, 0.0f),
    EAR(BodyPartEnum.HEAD, null, ModTags.Items.ORGAN_SLOT_EAR, 0.0f),
    LEFT_SHOULDER(BodyPartEnum.LEFT_ARM, ProstheticSlot.LEFT_ARM, ModTags.Items.ORGAN_SLOT_SHOULDER, 0.0f),
    RIGHT_SHOULDER(BodyPartEnum.RIGHT_ARM, ProstheticSlot.RIGHT_ARM, ModTags.Items.ORGAN_SLOT_SHOULDER, 0.0f),
    LEFT_FOREARM(BodyPartEnum.LEFT_ARM, ProstheticSlot.LEFT_ARM, ModTags.Items.ORGAN_SLOT_FOREARM, 0.0f),
    RIGHT_FOREARM(BodyPartEnum.RIGHT_ARM, ProstheticSlot.RIGHT_ARM, ModTags.Items.ORGAN_SLOT_FOREARM, 0.0f),
    CHEST(BodyPartEnum.CHEST, null, ModTags.Items.ORGAN_SLOT_CHEST, 1.0f),
    LEFT_ABDOMEN(BodyPartEnum.CHEST, null, ModTags.Items.ORGAN_SLOT_ABDOMEN, 0.65f),
    RIGHT_ABDOMEN(BodyPartEnum.CHEST, null, ModTags.Items.ORGAN_SLOT_ABDOMEN, 0.65f),
    BACK(BodyPartEnum.CHEST, null, ModTags.Items.ORGAN_SLOT_BACK, 0.0f);

    private final BodyPartEnum bodyPart;
    private final ProstheticSlot parentArmSlot;
    private final TagKey<Item> anatomicalTag;
    private final float coreEfficiency;
    private final String serializedName;

    InterfaceSlot(BodyPartEnum bodyPart,
                  ProstheticSlot parentArmSlot,
                  TagKey<Item> anatomicalTag,
                  float coreEfficiency) {
        this.bodyPart = bodyPart;
        this.parentArmSlot = parentArmSlot;
        this.anatomicalTag = anatomicalTag;
        this.coreEfficiency = coreEfficiency;
        this.serializedName = name().toLowerCase(Locale.ROOT);
    }

    public BodyPartEnum getBodyPart() {
        return bodyPart;
    }

    public ProstheticSlot parentArmSlot() {
        return parentArmSlot;
    }

    public TagKey<Item> getAnatomicalTag() {
        return anatomicalTag;
    }

    public float getCoreEfficiency() {
        return coreEfficiency;
    }

    public boolean isPrimaryCoreSlot() {
        return this == CHEST;
    }

    public boolean isSecondaryCoreSlot() {
        return this == LEFT_ABDOMEN || this == RIGHT_ABDOMEN;
    }

    public static InterfaceSlot byName(String name) {
        if (name == null) {
            return null;
        }
        for (InterfaceSlot slot : values()) {
            if (slot.name().equalsIgnoreCase(name)) {
                return slot;
            }
        }
        return null;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
