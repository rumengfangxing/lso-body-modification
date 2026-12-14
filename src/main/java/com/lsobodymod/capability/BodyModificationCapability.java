package com.lsobodymod.capability;

import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceNature;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.api.SlotContext;
import com.lsobodymod.registry.ModTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Default implementation of {@link IBodyModificationCapability}.
 */
public class BodyModificationCapability implements IBodyModificationCapability {
    private static final int DEFAULT_MAX_STAR_MARKS = 1;

    private final EnumMap<ProstheticSlot, LimbState> limbStates = new EnumMap<>(ProstheticSlot.class);
    private final EnumMap<InterfaceSlot, OrganMountState> organMounts = new EnumMap<>(InterfaceSlot.class);
    private final EnumSet<BodyPartEnum> starMarkedParts = EnumSet.noneOf(BodyPartEnum.class);
    private final EnumSet<ProstheticSlot> hiddenVanitySlots = EnumSet.noneOf(ProstheticSlot.class);

    private int maxStarMarks = DEFAULT_MAX_STAR_MARKS;
    private int combatLockTicks = 0;
    private long combatLockUntilGameTime = 0L;
    private HumanoidArm savedMainArm = HumanoidArm.RIGHT;
    private boolean mainArmForced = false;
    private boolean showAmputatedOverlay = true;
    private float airBuffer = 0.0f;
    private float maxAirBuffer = 0.0f;
    private int feBuffer = 0;
    private int maxFeBuffer = 0;
    private CompoundTag abdomenFluidTag = new CompoundTag();
    private int fuelBurnTicks = 0;
    private int toolHandRecipeIndex = 0;
    private boolean buffToggleActive = false;
    private int activeSkillCooldownTicks = 0;
    private int toolHandAnimState = 0;
    private int toolHandAnimTicks = 0;
    private int wrenchRepairCooldownTicks = 0;
    private long lastWrenchRepairTick = 0L;
    private boolean dirty = false;

    public BodyModificationCapability() {
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            limbStates.put(slot, new LimbState());
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            organMounts.put(slot, new OrganMountState());
        }
    }

    @Override
    public Set<BodyPartEnum> getStarMarkedParts() {
        return Collections.unmodifiableSet(starMarkedParts);
    }

    @Override
    public boolean isStarMarked(BodyPartEnum part) {
        return part != null && starMarkedParts.contains(part);
    }

    @Override
    public boolean setStarMarked(BodyPartEnum part, boolean marked) {
        if (part == null) {
            return false;
        }
        if (marked) {
            if (starMarkedParts.contains(part)) {
                return true;
            }
            if (starMarkedParts.size() >= maxStarMarks) {
                return false;
            }
            starMarkedParts.add(part);
            markDirty();
            return true;
        } else {
            if (starMarkedParts.remove(part)) {
                markDirty();
            }
            return true;
        }
    }

    @Override
    public void clearStarMarks() {
        if (!starMarkedParts.isEmpty()) {
            starMarkedParts.clear();
            markDirty();
        }
    }

    @Override
    public int getMaxStarMarks() {
        return maxStarMarks;
    }

    @Override
    public void setMaxStarMarks(int maxStarMarks) {
        int clamped = Math.max(0, maxStarMarks);
        boolean trimmed = false;
        while (starMarkedParts.size() > clamped) {
            BodyPartEnum last = null;
            for (BodyPartEnum part : starMarkedParts) {
                last = part;
            }
            if (last == null) {
                break;
            }
            starMarkedParts.remove(last);
            trimmed = true;
        }
        if (this.maxStarMarks != clamped || trimmed) {
            this.maxStarMarks = clamped;
            markDirty();
        }
    }

    @Override
    public LimbTrackType getBodyPartTrack(BodyPartEnum part) {
        if (part == null) {
            return LimbTrackType.NATIVE_FLESH;
        }
        return switch (part) {
            case LEFT_ARM -> getLimbState(ProstheticSlot.LEFT_ARM).getTrackType();
            case RIGHT_ARM -> getLimbState(ProstheticSlot.RIGHT_ARM).getTrackType();
            case LEFT_LEG -> getLimbState(ProstheticSlot.LEFT_LEG).getTrackType();
            case RIGHT_LEG -> getLimbState(ProstheticSlot.RIGHT_LEG).getTrackType();
            case LEFT_FOOT -> getLimbState(ProstheticSlot.LEFT_FOOT).getTrackType();
            case RIGHT_FOOT -> getLimbState(ProstheticSlot.RIGHT_FOOT).getTrackType();
            case HEAD, CHEST -> LimbTrackType.NATIVE_FLESH;
        };
    }

    @Override
    public LimbState getLimbState(ProstheticSlot slot) {
        if (slot == null) {
            return new LimbState();
        }
        return limbStates.computeIfAbsent(slot, k -> new LimbState());
    }

    @Override
    public void setLimbState(ProstheticSlot slot, LimbState state) {
        if (slot == null) {
            return;
        }
        LimbState target = getLimbState(slot);
        if (state == null) {
            target.resetToNative();
        } else {
            target.copyFrom(state);
        }
        markDirty();
    }

    @Override
    public Map<ProstheticSlot, LimbState> getAllLimbStates() {
        return Collections.unmodifiableMap(limbStates);
    }

    @Override
    public OrganMountState getOrganMount(InterfaceSlot slot) {
        if (slot == null) {
            return new OrganMountState();
        }
        return organMounts.computeIfAbsent(slot, k -> new OrganMountState());
    }

    @Override
    public void setOrganMount(InterfaceSlot slot, OrganMountState state) {
        if (slot == null) {
            return;
        }
        OrganMountState target = getOrganMount(slot);
        if (state == null) {
            target.clear();
        } else {
            target.copyFrom(state);
        }
        markDirty();
    }

    @Override
    public Map<InterfaceSlot, OrganMountState> getAllOrganMounts() {
        return Collections.unmodifiableMap(organMounts);
    }

    @Override
    public SlotContext getSlotContext(InterfaceSlot slot) {
        if (slot == null) {
            return null;
        }
        OrganMountState mount = getOrganMount(slot);
        InterfaceNature nature = resolveInterfaceNature(mount.getInterfaceStack());
        LimbTrackType track = slot.parentArmSlot() != null
                ? getLimbState(slot.parentArmSlot()).getTrackType()
                : getBodyPartTrack(slot.getBodyPart());
        return SlotContext.of(slot, nature, track);
    }

    public static InterfaceNature resolveInterfaceNature(ItemStack interfaceStack) {
        if (interfaceStack == null || interfaceStack.isEmpty()) {
            return null;
        }
        if (interfaceStack.is(ModTags.Items.INTERFACES_MECHANICAL)) {
            return InterfaceNature.MECHANICAL;
        }
        if (interfaceStack.is(ModTags.Items.INTERFACES_BIONIC)) {
            return InterfaceNature.BIONIC;
        }
        return null;
    }

    @Override
    public int getCombatLockTicks() {
        return combatLockTicks;
    }

    @Override
    public void setCombatLockTicks(int ticks) {
        int clamped = Math.max(0, ticks);
        if (this.combatLockTicks != clamped) {
            this.combatLockTicks = clamped;
            markDirty();
        }
    }

    @Override
    public void decrementCooldownTicksSilent() {
        if (this.combatLockTicks > 0) {
            this.combatLockTicks--;
            if (this.combatLockTicks == 0) {
                markDirty();
            }
        }
        if (this.wrenchRepairCooldownTicks > 0) {
            this.wrenchRepairCooldownTicks--;
        }
    }

    @Override
    public long getCombatLockUntilGameTime() {
        return combatLockUntilGameTime;
    }

    @Override
    public void setCombatLockUntilGameTime(long gameTime) {
        if (this.combatLockUntilGameTime != gameTime) {
            this.combatLockUntilGameTime = gameTime;
            markDirty();
        }
    }

    @Override
    public HumanoidArm getSavedMainArm() {
        return savedMainArm;
    }

    @Override
    public void setSavedMainArm(HumanoidArm arm) {
        HumanoidArm resolved = arm != null ? arm : HumanoidArm.RIGHT;
        if (this.savedMainArm != resolved) {
            this.savedMainArm = resolved;
            markDirty();
        }
    }

    @Override
    public boolean isMainArmForced() {
        return mainArmForced;
    }

    @Override
    public void setMainArmForced(boolean forced) {
        if (this.mainArmForced != forced) {
            this.mainArmForced = forced;
            markDirty();
        }
    }

    @Override
    public boolean isShowAmputatedOverlay() {
        return showAmputatedOverlay;
    }

    @Override
    public void setShowAmputatedOverlay(boolean show) {
        if (this.showAmputatedOverlay != show) {
            this.showAmputatedOverlay = show;
            markDirty();
        }
    }

    @Override
    public Set<ProstheticSlot> getHiddenVanitySlots() {
        return Collections.unmodifiableSet(hiddenVanitySlots);
    }

    @Override
    public boolean isSlotVanityHidden(ProstheticSlot slot) {
        return slot != null && hiddenVanitySlots.contains(slot);
    }

    @Override
    public void setSlotVanityHidden(ProstheticSlot slot, boolean hidden) {
        if (slot == null) {
            return;
        }
        boolean changed = hidden ? hiddenVanitySlots.add(slot) : hiddenVanitySlots.remove(slot);
        if (changed) {
            markDirty();
        }
    }

    @Override
    public float getAirBuffer() {
        return airBuffer;
    }

    @Override
    public void setAirBuffer(float airBuffer) {
        float finite = (Float.isNaN(airBuffer) || Float.isInfinite(airBuffer)) ? 0.0f : airBuffer;
        float clamped = this.maxAirBuffer <= 0.0f ? 0.0f : Math.max(0.0f, Math.min(this.maxAirBuffer, finite));
        if (this.airBuffer != clamped) {
            this.airBuffer = clamped;
            markDirty();
        }
    }

    @Override
    public float getMaxAirBuffer() {
        return maxAirBuffer;
    }

    @Override
    public void setMaxAirBuffer(float maxAirBuffer) {
        float finite = (Float.isNaN(maxAirBuffer) || Float.isInfinite(maxAirBuffer)) ? 0.0f : maxAirBuffer;
        float clamped = Math.max(0.0f, finite);
        if (this.maxAirBuffer != clamped) {
            this.maxAirBuffer = clamped;
            if (this.airBuffer > this.maxAirBuffer) {
                this.airBuffer = this.maxAirBuffer;
            }
            markDirty();
        }
    }

    @Override
    public int getFeBuffer() {
        return feBuffer;
    }

    @Override
    public void setFeBuffer(int feBuffer) {
        int clamped = this.maxFeBuffer <= 0 ? 0 : Math.max(0, Math.min(this.maxFeBuffer, feBuffer));
        if (this.feBuffer != clamped) {
            this.feBuffer = clamped;
            markDirty();
        }
    }

    @Override
    public int getMaxFeBuffer() {
        return maxFeBuffer;
    }

    @Override
    public void setMaxFeBuffer(int maxFeBuffer) {
        int clamped = Math.max(0, maxFeBuffer);
        if (this.maxFeBuffer != clamped) {
            this.maxFeBuffer = clamped;
            if (this.feBuffer > this.maxFeBuffer) {
                this.feBuffer = this.maxFeBuffer;
            }
            markDirty();
        }
    }

    @Override
    public CompoundTag getAbdomenFluidTag() {
        return abdomenFluidTag.copy();
    }

    @Override
    public void setAbdomenFluidTag(CompoundTag fluidTag) {
        CompoundTag next = fluidTag != null ? fluidTag.copy() : new CompoundTag();
        if (!this.abdomenFluidTag.equals(next)) {
            this.abdomenFluidTag = next;
            markDirty();
        }
    }

    @Override
    public int getFuelBurnTicks() {
        return fuelBurnTicks;
    }

    @Override
    public void setFuelBurnTicks(int fuelBurnTicks) {
        int clamped = Math.max(0, fuelBurnTicks);
        if (this.fuelBurnTicks != clamped) {
            this.fuelBurnTicks = clamped;
            markDirty();
        }
    }

    @Override
    public int getToolHandRecipeIndex() {
        return toolHandRecipeIndex;
    }

    @Override
    public void setToolHandRecipeIndex(int toolHandRecipeIndex) {
        int clamped = Math.max(0, toolHandRecipeIndex);
        if (this.toolHandRecipeIndex != clamped) {
            this.toolHandRecipeIndex = clamped;
            markDirty();
        }
    }

    @Override
    public boolean isBuffToggleActive() {
        return buffToggleActive;
    }

    @Override
    public void setBuffToggleActive(boolean buffToggleActive) {
        if (this.buffToggleActive != buffToggleActive) {
            this.buffToggleActive = buffToggleActive;
            markDirty();
        }
    }

    @Override
    public int getActiveSkillCooldownTicks() {
        return activeSkillCooldownTicks;
    }

    @Override
    public void setActiveSkillCooldownTicks(int cooldownTicks) {
        int clamped = Math.max(0, cooldownTicks);
        if (this.activeSkillCooldownTicks != clamped) {
            this.activeSkillCooldownTicks = clamped;
            markDirty();
        }
    }

    @Override
    public int getToolHandAnimState() {
        return toolHandAnimState;
    }

    @Override
    public void setToolHandAnimState(int animState) {
        int clamped = Math.max(0, Math.min(5, animState));
        if (this.toolHandAnimState != clamped) {
            this.toolHandAnimState = clamped;
            markDirty();
        }
    }

    @Override
    public int getToolHandAnimTicks() {
        return toolHandAnimTicks;
    }

    @Override
    public void setToolHandAnimTicks(int animTicks) {
        int clamped = Math.max(0, animTicks);
        if (this.toolHandAnimTicks != clamped) {
            this.toolHandAnimTicks = clamped;
            markDirty();
        }
    }

    @Override
    public void decrementToolHandAnimTicksSilent() {
        if (this.toolHandAnimTicks > 0) {
            this.toolHandAnimTicks--;
        }
    }

    @Override
    public int getWrenchRepairCooldownTicks() {
        return wrenchRepairCooldownTicks;
    }

    @Override
    public void setWrenchRepairCooldownTicks(int ticks) {
        int clamped = Math.max(0, ticks);
        if (this.wrenchRepairCooldownTicks != clamped) {
            this.wrenchRepairCooldownTicks = clamped;
            markDirty();
        }
    }

    @Override
    public long getLastWrenchRepairTick() {
        return lastWrenchRepairTick;
    }

    @Override
    public void setLastWrenchRepairTick(long gameTime) {
        long clamped = Math.max(0L, gameTime);
        if (this.lastWrenchRepairTick != clamped) {
            this.lastWrenchRepairTick = clamped;
            markDirty();
        }
    }

    @Override
    public boolean isDirty() {
        return dirty;
    }

    @Override
    public void setDirty(boolean dirty) {
        this.dirty = dirty;
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag root = new CompoundTag();

        CompoundTag limbsTag = new CompoundTag();
        for (Map.Entry<ProstheticSlot, LimbState> entry : limbStates.entrySet()) {
            limbsTag.put(entry.getKey().name(), entry.getValue().serializeNBT());
        }
        root.put("Limbs", limbsTag);

        CompoundTag mountsTag = new CompoundTag();
        for (Map.Entry<InterfaceSlot, OrganMountState> entry : organMounts.entrySet()) {
            mountsTag.put(entry.getKey().name(), entry.getValue().serializeNBT());
        }
        root.put("OrganMounts", mountsTag);

        ListTag starList = new ListTag();
        for (BodyPartEnum part : starMarkedParts) {
            starList.add(StringTag.valueOf(part.name()));
        }
        root.put("StarMarkedParts", starList);
        root.putInt("MaxStarMarks", maxStarMarks);
        root.putInt("CombatLockTicks", combatLockTicks);
        root.putLong("CombatLockUntil", combatLockUntilGameTime);
        root.putString("SavedMainArm", savedMainArm.name());
        root.putBoolean("MainArmForced", mainArmForced);
        root.putBoolean("ShowAmputatedOverlay", showAmputatedOverlay);
        ListTag vanityList = new ListTag();
        for (ProstheticSlot vs : hiddenVanitySlots) {
            vanityList.add(StringTag.valueOf(vs.name()));
        }
        root.put("HiddenVanitySlots", vanityList);
        root.putFloat("AirBuffer", airBuffer);
        root.putFloat("MaxAirBuffer", maxAirBuffer);
        root.putInt("FeBuffer", feBuffer);
        root.putInt("MaxFeBuffer", maxFeBuffer);
        if (!abdomenFluidTag.isEmpty()) {
            root.put("AbdomenFluidTag", abdomenFluidTag.copy());
        }
        root.putInt("FuelBurnTicks", fuelBurnTicks);
        root.putInt("ToolHandRecipeIndex", toolHandRecipeIndex);
        root.putBoolean("BuffToggleActive", buffToggleActive);
        root.putInt("ActiveSkillCooldownTicks", activeSkillCooldownTicks);
        root.putInt("ToolHandAnimState", toolHandAnimState);
        root.putInt("ToolHandAnimTicks", toolHandAnimTicks);
        root.putInt("WrenchRepairCooldownTicks", wrenchRepairCooldownTicks);
        root.putLong("LastWrenchRepairTick", lastWrenchRepairTick);

        return root;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        if (nbt == null) {
            return;
        }

        for (ProstheticSlot slot : ProstheticSlot.values()) {
            getLimbState(slot).resetToNative();
        }
        if (nbt.contains("Limbs", Tag.TAG_COMPOUND)) {
            CompoundTag limbsTag = nbt.getCompound("Limbs");
            for (String key : limbsTag.getAllKeys()) {
                ProstheticSlot slot = ProstheticSlot.byName(key);
                if (slot != null) {
                    getLimbState(slot).deserializeNBT(limbsTag.getCompound(key));
                }
            }
        }

        for (InterfaceSlot slot : InterfaceSlot.values()) {
            getOrganMount(slot).clear();
        }
        if (nbt.contains("OrganMounts", Tag.TAG_COMPOUND)) {
            CompoundTag mountsTag = nbt.getCompound("OrganMounts");
            for (String key : mountsTag.getAllKeys()) {
                InterfaceSlot slot = InterfaceSlot.byName(key);
                if (slot != null) {
                    getOrganMount(slot).deserializeNBT(mountsTag.getCompound(key));
                }
            }
        }

        this.maxStarMarks = nbt.contains("MaxStarMarks") ? Math.max(0, nbt.getInt("MaxStarMarks")) : DEFAULT_MAX_STAR_MARKS;
        this.starMarkedParts.clear();
        if (nbt.contains("StarMarkedParts", Tag.TAG_LIST)) {
            ListTag starList = nbt.getList("StarMarkedParts", Tag.TAG_STRING);
            for (int i = 0; i < starList.size(); i++) {
                String raw = starList.getString(i);
                if (raw == null || raw.isEmpty()) {
                    continue;
                }
                try {
                    BodyPartEnum part = BodyPartEnum.valueOf(raw);
                    if (part != null && this.starMarkedParts.size() < this.maxStarMarks) {
                        this.starMarkedParts.add(part);
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        this.combatLockTicks = Math.max(0, nbt.getInt("CombatLockTicks"));
        this.combatLockUntilGameTime = nbt.getLong("CombatLockUntil");
        this.hiddenVanitySlots.clear();
        if (nbt.contains("HiddenVanitySlots", Tag.TAG_LIST)) {
            ListTag vanityList = nbt.getList("HiddenVanitySlots", Tag.TAG_STRING);
            for (int i = 0; i < vanityList.size(); i++) {
                ProstheticSlot vs = ProstheticSlot.byName(vanityList.getString(i));
                if (vs != null) {
                    this.hiddenVanitySlots.add(vs);
                }
            }
        }
        if (nbt.contains("SavedMainArm", Tag.TAG_STRING)) {
            String armName = nbt.getString("SavedMainArm");
            this.savedMainArm = "LEFT".equalsIgnoreCase(armName) ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        } else {
            this.savedMainArm = HumanoidArm.RIGHT;
        }
        this.mainArmForced = nbt.getBoolean("MainArmForced");
        this.showAmputatedOverlay = !nbt.contains("ShowAmputatedOverlay") || nbt.getBoolean("ShowAmputatedOverlay");
        setMaxAirBuffer(nbt.getFloat("MaxAirBuffer"));
        setAirBuffer(nbt.getFloat("AirBuffer"));
        setMaxFeBuffer(nbt.getInt("MaxFeBuffer"));
        setFeBuffer(nbt.getInt("FeBuffer"));
        this.abdomenFluidTag = nbt.contains("AbdomenFluidTag", Tag.TAG_COMPOUND)
                ? nbt.getCompound("AbdomenFluidTag").copy()
                : new CompoundTag();
        this.fuelBurnTicks = Math.max(0, nbt.getInt("FuelBurnTicks"));
        this.toolHandRecipeIndex = Math.max(0, nbt.getInt("ToolHandRecipeIndex"));
        this.buffToggleActive = nbt.getBoolean("BuffToggleActive");
        this.activeSkillCooldownTicks = Math.max(0, nbt.getInt("ActiveSkillCooldownTicks"));
        this.toolHandAnimState = Math.max(0, Math.min(5, nbt.getInt("ToolHandAnimState")));
        this.toolHandAnimTicks = Math.max(0, nbt.getInt("ToolHandAnimTicks"));
        this.wrenchRepairCooldownTicks = Math.max(0, nbt.getInt("WrenchRepairCooldownTicks"));
        this.lastWrenchRepairTick = Math.max(0L, nbt.getLong("LastWrenchRepairTick"));
        this.dirty = false;
    }

    @Override
    public void copyFrom(IBodyModificationCapability other) {
        if (other == null) {
            return;
        }
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            getLimbState(slot).copyFrom(other.getLimbState(slot));
        }
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            getOrganMount(slot).copyFrom(other.getOrganMount(slot));
        }
        this.maxStarMarks = other.getMaxStarMarks();
        this.starMarkedParts.clear();
        this.starMarkedParts.addAll(other.getStarMarkedParts());
        this.combatLockTicks = other.getCombatLockTicks();
        this.combatLockUntilGameTime = other.getCombatLockUntilGameTime();
        this.savedMainArm = other.getSavedMainArm() != null ? other.getSavedMainArm() : HumanoidArm.RIGHT;
        this.mainArmForced = other.isMainArmForced();
        this.showAmputatedOverlay = other.isShowAmputatedOverlay();
        this.hiddenVanitySlots.clear();
        this.hiddenVanitySlots.addAll(other.getHiddenVanitySlots());
        this.maxAirBuffer = other.getMaxAirBuffer();
        this.airBuffer = other.getAirBuffer();
        this.maxFeBuffer = other.getMaxFeBuffer();
        this.feBuffer = other.getFeBuffer();
        this.abdomenFluidTag = other.getAbdomenFluidTag();
        this.fuelBurnTicks = other.getFuelBurnTicks();
        this.toolHandRecipeIndex = other.getToolHandRecipeIndex();
        this.buffToggleActive = other.isBuffToggleActive();
        this.activeSkillCooldownTicks = other.getActiveSkillCooldownTicks();
        this.toolHandAnimState = other.getToolHandAnimState();
        this.toolHandAnimTicks = other.getToolHandAnimTicks();
        this.wrenchRepairCooldownTicks = other.getWrenchRepairCooldownTicks();
        this.lastWrenchRepairTick = other.getLastWrenchRepairTick();
        markDirty();
    }
}
