package com.lsobodymod.api;

import net.minecraft.util.StringRepresentable;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import java.util.Locale;

/**
 * The 8 paired prosthetic/limb slots on a player, mapped to LSO's {@link BodyPartEnum}.
 */
public enum ProstheticSlot implements StringRepresentable {
    LEFT_ARM(BodyPartEnum.LEFT_ARM, LimbSide.LEFT, Kind.ARM),
    RIGHT_ARM(BodyPartEnum.RIGHT_ARM, LimbSide.RIGHT, Kind.ARM),
    LEFT_HAND(BodyPartEnum.LEFT_ARM, LimbSide.LEFT, Kind.HAND),
    RIGHT_HAND(BodyPartEnum.RIGHT_ARM, LimbSide.RIGHT, Kind.HAND),
    LEFT_LEG(BodyPartEnum.LEFT_LEG, LimbSide.LEFT, Kind.LEG),
    RIGHT_LEG(BodyPartEnum.RIGHT_LEG, LimbSide.RIGHT, Kind.LEG),
    LEFT_FOOT(BodyPartEnum.LEFT_FOOT, LimbSide.LEFT, Kind.FOOT),
    RIGHT_FOOT(BodyPartEnum.RIGHT_FOOT, LimbSide.RIGHT, Kind.FOOT);

    private enum Kind {
        ARM, HAND, LEG, FOOT
    }

    private final BodyPartEnum bodyPart;
    private final LimbSide side;
    private final Kind kind;
    private final String serializedName;

    ProstheticSlot(BodyPartEnum bodyPart, LimbSide side, Kind kind) {
        this.bodyPart = bodyPart;
        this.side = side;
        this.kind = kind;
        this.serializedName = name().toLowerCase(Locale.ROOT);
    }

    public BodyPartEnum getBodyPart() {
        return bodyPart;
    }

    public LimbSide getSide() {
        return side;
    }

    public boolean isArm() {
        return kind == Kind.ARM;
    }

    public boolean isHand() {
        return kind == Kind.HAND;
    }

    public boolean isLeg() {
        return kind == Kind.LEG;
    }

    public boolean isFoot() {
        return kind == Kind.FOOT;
    }

    public ProstheticSlot opposite() {
        return switch (this) {
            case LEFT_ARM -> RIGHT_ARM;
            case RIGHT_ARM -> LEFT_ARM;
            case LEFT_HAND -> RIGHT_HAND;
            case RIGHT_HAND -> LEFT_HAND;
            case LEFT_LEG -> RIGHT_LEG;
            case RIGHT_LEG -> LEFT_LEG;
            case LEFT_FOOT -> RIGHT_FOOT;
            case RIGHT_FOOT -> LEFT_FOOT;
        };
    }

    public static ProstheticSlot byName(String name) {
        if (name == null) {
            return null;
        }
        for (ProstheticSlot slot : values()) {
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
