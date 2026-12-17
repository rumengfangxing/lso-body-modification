package com.lsobodymod.menu;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyPartBehavior;
import com.lsobodymod.compat.biomancy.BiomancyIntegrationBridge;
import com.lsobodymod.registry.ModSounds;
import com.lsobodymod.api.IScaledMechProsthetic;
import com.lsobodymod.api.InterfaceNature;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationCapability;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.compat.biomass.BiomassBridgeRegistry;
import com.lsobodymod.compat.biomass.IBiomassBridge;
import com.lsobodymod.data.CraftedProstheticMaterialManager;
import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.item.BioStabilizerSerumItem;
import com.lsobodymod.item.CopperFluidSacItem;
import com.lsobodymod.item.CraftedProstheticItem;
import com.lsobodymod.item.ElectricCoreItem;
import com.lsobodymod.item.FurnaceCoreItem;
import com.lsobodymod.item.PneumaticCoreItem;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import com.lsobodymod.logic.BioOrganHandler;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.FuelHelper;
import com.lsobodymod.logic.GrowthFormulaHelper;
import com.lsobodymod.logic.HandLockHandler;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.SlotCompatibilityValidator;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.SyncBodyModificationPacket;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyDamageUtil;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.BodyPartEnum;
import sfiomn.legendarysurvivaloverhaul.api.bodydamage.IBodyDamageCapability;
import sfiomn.legendarysurvivaloverhaul.api.data.json.JsonHealingConsumable;
import sfiomn.legendarysurvivaloverhaul.api.data.manager.BodyDamageDataManager;
import sfiomn.legendarysurvivaloverhaul.common.items.heal.BodyHealingItem;
import sfiomn.legendarysurvivaloverhaul.util.CapabilityUtil;

/**
 * Server-backed container menu for the dual-column {@code PLAYER LIMBS} interface.
 * Holds the standard {@code 9×4} player inventory aligned to the bottom of the right
 * operation panel and performs authoritative server-side validation for prosthetic/interface/organ
 * installation, hold-to-strip removal, combat-lock enforcement, and quick care actions.
 */
public class PlayerLimbsMenu extends AbstractContainerMenu {
    public static final int GUI_WIDTH = 348;
    public static final int GUI_HEIGHT = 220;
    public static final int LEFT_PANEL_WIDTH = 150;
    public static final int RIGHT_PANEL_WIDTH = 198;

    public static final int INV_FRAME_X = 161;
    public static final int INV_FRAME_Y = 132;
    public static final int INV_FRAME_WIDTH = 176;
    public static final int INV_X = 169;
    public static final int INV_Y = 137;
    public static final int HOTBAR_Y = 195;

    private static final float BIO_BREAK_IN_STABILITY = 35.0f;
    private static final float MECH_DEFAULT_MAX_ENERGY = 100.0f;
    private static final float MECH_DEFAULT_MAX_DURABILITY = 100.0f;
    private static final float ORGAN_DEFAULT_MAX_ENERGY = 100.0f;
    private static final float STRIP_SELF_HARM_HP = 6.0f;
    private static final float STRIP_SELF_HARM_LIMB = 4.0f;
    private static final long WRENCH_REPAIR_COOLDOWN_TICKS = 20L;
    private static final String TAG_STORED_ENERGY = "lsobodymod_energy";
    private static final String TAG_STORED_DURABILITY = "lsobodymod_durability";
    private static final String TAG_STORED_MAX_DURABILITY = "lsobodymod_max_durability";
    private static final String TAG_STORED_HP_RATIO = "lsobodymod_hp_ratio";

    private static final TagKey<Item> FORGE_WRENCH_TAG =
            ItemTags.create(new ResourceLocation("forge", "tools/wrench"));

    public PlayerLimbsMenu(int containerId, Inventory playerInv, FriendlyByteBuf extraData) {
        this(containerId, playerInv);
    }

    public PlayerLimbsMenu(int containerId, Inventory playerInv) {
        super(ModMenus.PLAYER_LIMBS_MENU.get(), containerId);

        // Main inventory (3x9 = 27 slots)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }

        // Hotbar (1x9 = 9 slots)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player != null && player.isAlive();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index < 27) {
            if (!this.moveItemStackTo(stack, 27, 36, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveItemStackTo(stack, 0, 27, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        return copy;
    }

    // --- Server-side authoritative actions ---

    public void handleInstallProsthetic(ServerPlayer player, ProstheticSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            return;
        }

        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            if (!SlotCompatibilityValidator.canInstallProsthetic(cap, slot, carried)) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.incompatible_prosthetic"), true);
                return;
            }

            boolean isNative = carried.is(ModTags.Items.NATIVE_LIMBS);
            boolean isBio = carried.is(ModTags.Items.PROSTHETICS_BIO);
            boolean isMech = carried.is(ModTags.Items.PROSTHETICS_MECH);
            if (!isNative && !isBio && !isMech) {
                var apiTrack = BodyModApi.resolveTrackForStack(carried, null);
                if (apiTrack != null && apiTrack.requiresWrenchToStrip()) {
                    isMech = true;
                } else {
                    isBio = true;
                }
            }

            LimbState limb = cap.getLimbState(slot);
            ItemStack previous = limb.getProstheticStack().copy();
            if (!previous.isEmpty()) {
                IBodyPartBehavior prevBehavior = BodyModApi.getPartBehavior(previous);
                if (prevBehavior != null) {
                    prevBehavior.onRemoved(player, cap, slot, null, previous);
                }
                if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
                    writeMechStateToStack(previous, limb);
                }
                returnStackToPlayer(player, previous);
            }

            ItemStack toInstall = carried.split(1);
            setCarried(carried);

            if (isNative) {
                limb.setTrackType(LimbTrackType.NATIVE_FLESH);
                limb.setProstheticStack(ItemStack.EMPTY);
                limb.setStability(BIO_BREAK_IN_STABILITY);
                limb.setMaxStructuralDurability(0.0f);
                limb.setStructuralDurability(0.0f);
                limb.setMaxEnergy(0.0f);
                limb.setEnergy(0.0f);
                limb.setAmputated(false);
                if (hasStoredFloat(toInstall, TAG_STORED_HP_RATIO)) {
                    float ratio = Math.max(0.0f, Math.min(1.0f, readStoredFloat(toInstall, TAG_STORED_HP_RATIO, 1.0f)));
                    IBodyDamageCapability lsoCap = CapabilityUtil.getBodyDamageCapability(player);
                    if (lsoCap != null) {
                        float maxHp = lsoCap.getBodyPartMaxHealth(slot.getBodyPart());
                        lsoCap.setBodyPartDamage(slot.getBodyPart(), maxHp * (1.0f - ratio));
                        lsoCap.setManualDirty();
                    }
                }
            } else if (isBio) {
                limb.setTrackType(LimbTrackType.BIO_PROSTHETIC);
                limb.setProstheticStack(toInstall);
                limb.setStability(BIO_BREAK_IN_STABILITY);
                limb.setMaxStructuralDurability(0.0f);
                limb.setStructuralDurability(0.0f);
                limb.setMaxEnergy(0.0f);
                limb.setEnergy(0.0f);
                limb.setAmputated(false);
            } else {
                limb.setTrackType(LimbTrackType.MECH_PROSTHETIC);
                limb.setProstheticStack(toInstall);
                limb.setStability(LimbState.DEFAULT_NATIVE_STABILITY);
                float maxDur;
                if (toInstall.getItem() instanceof CraftedProstheticItem) {
                    CraftedProstheticMaterialManager.MaterialSpec mat =
                            CraftedProstheticMaterialManager.get(CraftedProstheticItem.getMaterialId(toInstall));
                    float baseDur = mat != null ? mat.baseDurability() : MECH_DEFAULT_MAX_DURABILITY;
                    float kMod = mat != null ? mat.kMod() : 0.25f;
                    float kHp = mat != null ? mat.kHp() : 0.25f;
                    maxDur = GrowthFormulaHelper.computeMaxDurability(baseDur, kMod, kHp, cap, player);
                } else if (toInstall.getItem() instanceof IScaledMechProsthetic scaled) {
                    maxDur = GrowthFormulaHelper.computeMaxDurability(
                            scaled.getBaseDurability(toInstall),
                            scaled.getKMod(toInstall),
                            scaled.getKHp(toInstall),
                            cap,
                            player
                    );
                } else if (toInstall.isDamageableItem()) {
                    maxDur = Math.max(1.0f, toInstall.getMaxDamage());
                } else {
                    maxDur = Math.max(1.0f, readStoredFloat(toInstall, TAG_STORED_MAX_DURABILITY, MECH_DEFAULT_MAX_DURABILITY));
                }
                float curDur;
                if (hasStoredFloat(toInstall, TAG_STORED_DURABILITY)) {
                    float storedDur = readStoredFloat(toInstall, TAG_STORED_DURABILITY, maxDur);
                    if (toInstall.getItem() instanceof CraftedProstheticItem
                            || toInstall.getItem() instanceof IScaledMechProsthetic) {
                        float storedMax = Math.max(1.0f, readStoredFloat(toInstall, TAG_STORED_MAX_DURABILITY, maxDur));
                        float ratio = Math.max(0.0f, Math.min(1.0f, storedDur / storedMax));
                        curDur = maxDur * ratio;
                    } else {
                        curDur = Math.min(maxDur, storedDur);
                    }
                } else if (toInstall.isDamageableItem()) {
                    curDur = Math.max(0.0f, maxDur - toInstall.getDamageValue());
                } else {
                    curDur = maxDur;
                }
                limb.setMaxStructuralDurability(maxDur);
                limb.setStructuralDurability(curDur);
                limb.setMaxEnergy(MECH_DEFAULT_MAX_ENERGY);
                limb.setEnergy(readStoredEnergy(toInstall, 0.0f));
                limb.setAmputated(false);

                // No-interface arms reject all mounts; standard mechanical arms reject bionic mounts.
                if (toInstall.is(ModTags.Items.NO_INTERFACE_ARM)) {
                    popAllArmInterfaces(player, cap, slot);
                } else {
                    popIncompatibleBionicInterfaces(player, cap, slot);
                }
            }

            IBodyPartBehavior newLimbBehavior = BodyModApi.getPartBehavior(toInstall);
            if (newLimbBehavior != null) {
                newLimbBehavior.onInstalled(player, cap, slot, null, toInstall);
            }
            PowerAndCoreLogic.recomputePowerState(player, cap);
            syncCapability(player, cap);
            HandLockHandler.syncHandLock(player);
        });
    }

    public void handleInstallInterface(ServerPlayer player, InterfaceSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            return;
        }

        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            if (!SlotCompatibilityValidator.canInstallInterface(cap, slot, carried)) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.incompatible_interface"), true);
                return;
            }

            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasOrgan()) {
                ItemStack oldOrgan = extractMountedOrganForReturn(cap, mount);
                IBodyPartBehavior oldBehavior = BodyModApi.getPartBehavior(oldOrgan);
                if (oldBehavior != null) {
                    oldBehavior.onRemoved(player, cap, null, slot, oldOrgan);
                }
                returnStackToPlayer(player, oldOrgan);
                mount.setOrganStack(ItemStack.EMPTY);
                mount.setMaxLocalEnergy(0.0f);
                mount.setLocalEnergy(0.0f);
                mount.setLocalStability(LimbState.DEFAULT_NATIVE_STABILITY);
            }
            if (mount.hasInterface()) {
                returnStackToPlayer(player, mount.getInterfaceStack().copy());
            }

            ItemStack toInstall = carried.split(1);
            setCarried(carried);
            mount.setInterfaceStack(toInstall);

            PowerAndCoreLogic.recomputePowerState(player, cap);
            syncCapability(player, cap);
        });
    }

    public void handleInstallOrgan(ServerPlayer player, InterfaceSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            return;
        }

        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            if (!SlotCompatibilityValidator.canInstallOrgan(cap, slot, carried)) {
                if (carried.getItem() instanceof BioOrganItem && !BioOrganItem.isPurified(carried)) {
                    player.displayClientMessage(Component.translatable("message.lsobodymod.bio_organ_unpurified"), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.lsobodymod.incompatible_organ"), true);
                }
                return;
            }

            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasOrgan()) {
                ItemStack oldOrgan = extractMountedOrganForReturn(cap, mount);
                IBodyPartBehavior oldBehavior = BodyModApi.getPartBehavior(oldOrgan);
                if (oldBehavior != null) {
                    oldBehavior.onRemoved(player, cap, null, slot, oldOrgan);
                }
                returnStackToPlayer(player, oldOrgan);
            }

            ItemStack toInstall = carried.split(1);
            setCarried(carried);
            mount.setOrganStack(toInstall);
            if (toInstall.is(ModTags.Items.ORGANS_BIO)) {
                float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
                if (toInstall.is(ModItems.BROOD_POUCH.get())) {
                    float maxBrood = Math.max(3.0f, Math.min(8.0f,
                            Math.round(GrowthFormulaHelper.computeScaledCapacity(3.0f, 0.50f, 0.50f, cap, bioSU, 0.0f))));
                    mount.setMaxLocalEnergy(maxBrood);
                    mount.setLocalEnergy(readStoredEnergy(toInstall, 1.0f));
                } else if (toInstall.is(ModItems.FUNGAL_SAC.get()) && slot.isSecondaryCoreSlot()) {
                    float maxReserve = GrowthFormulaHelper.computeScaledCapacity(50.0f, 0.50f, 0.50f, cap, bioSU, 0.0f);
                    mount.setMaxLocalEnergy(maxReserve);
                    mount.setLocalEnergy(readStoredEnergy(toInstall, 0.0f));
                } else {
                    mount.setMaxLocalEnergy(0.0f);
                    mount.setLocalEnergy(0.0f);
                }
                mount.setLocalStability(BIO_BREAK_IN_STABILITY);
            } else {
                float baseMax = ORGAN_DEFAULT_MAX_ENERGY;
                if (toInstall.getItem() instanceof FurnaceCoreItem furnace) {
                    baseMax = GrowthFormulaHelper.computeScaledCapacity(
                            furnace.getBaseMaxEnergy(), 0.50f, 0.35f, cap,
                            PowerAndCoreLogic.getAvailableSU(player, cap), PowerAndCoreLogic.getUpkeepSU(cap)
                    );
                } else if (toInstall.getItem() instanceof PneumaticCoreItem pneumatic) {
                    baseMax = GrowthFormulaHelper.computeScaledCapacity(
                            pneumatic.getBaseMaxEnergy(), 0.45f, 0.35f, cap,
                            PowerAndCoreLogic.getAvailableSU(player, cap), PowerAndCoreLogic.getUpkeepSU(cap)
                    );
                }
                mount.setMaxLocalEnergy(baseMax);
                mount.setLocalEnergy(readStoredEnergy(toInstall, 0.0f));
                mount.setLocalStability(LimbState.DEFAULT_NATIVE_STABILITY);
            }
            mount.setActive(true);
            if (toInstall.is(ModItems.COPPER_FLUID_SAC.get())) {
                FluidSacHandler.onInstallFluidSac(cap, toInstall);
            }

            IBodyPartBehavior installedBehavior = BodyModApi.getPartBehavior(toInstall);
            if (installedBehavior != null) {
                installedBehavior.onInstalled(player, cap, null, slot, toInstall);
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    toInstall.is(ModTags.Items.ORGANS_BIO) ? ModSounds.SURGERY_INSTALL_BIO.get() : ModSounds.SURGERY_INSTALL_MECH.get(),
                    SoundSource.PLAYERS, 0.75f, 1.05f);
            PowerAndCoreLogic.recomputePowerState(player, cap);
            if (toInstall.getItem() instanceof ElectricCoreItem electric) {
                int itemFe = ElectricCoreItem.getStoredFe(toInstall);
                if (itemFe > 0) {
                    cap.setFeBuffer(cap.getFeBuffer() + itemFe);
                }
                ElectricCoreItem.setStoredFe(toInstall, 0, electric.getBaseMaxFe());
            }
            syncCapability(player, cap);
        });
    }

    public void handleStripLimb(ServerPlayer player, ProstheticSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            if (!SlotCompatibilityValidator.canStripProsthetic(cap, slot)) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.cannot_strip_limb"), true);
                return;
            }

            LimbState limb = cap.getLimbState(slot);
            if (limb.isAmputated()) {
                return;
            }

            LimbTrackType track = limb.getTrackType();
            boolean bioOrNative = track != LimbTrackType.MECH_PROSTHETIC;
            if (track == LimbTrackType.MECH_PROSTHETIC) {
                if (!hasWrench(player)) {
                    player.displayClientMessage(Component.translatable("message.lsobodymod.wrench_required"), true);
                    return;
                }
                damageWrench(player, 1);
            }

            stripSingleLimbAndReturn(player, cap, slot, limb);

            // Cascade-strip child hand/foot and return mounted interfaces/organs BEFORE self-harm damage
            // so lethal self-harm cannot destroy popped items on death.
            if (slot.isArm()) {
                ProstheticSlot childHand = slot == ProstheticSlot.LEFT_ARM
                        ? ProstheticSlot.LEFT_HAND
                        : ProstheticSlot.RIGHT_HAND;
                LimbState handState = cap.getLimbState(childHand);
                if (!handState.isAmputated()) {
                    stripSingleLimbAndReturn(player, cap, childHand, handState);
                }
                for (InterfaceSlot iSlot : InterfaceSlot.values()) {
                    if (iSlot.parentArmSlot() == slot) {
                        popInterfaceMount(player, cap, iSlot, cap.getOrganMount(iSlot));
                    }
                }
            } else if (slot.isLeg()) {
                ProstheticSlot childFoot = slot == ProstheticSlot.LEFT_LEG
                        ? ProstheticSlot.LEFT_FOOT
                        : ProstheticSlot.RIGHT_FOOT;
                LimbState footState = cap.getLimbState(childFoot);
                if (!footState.isAmputated()) {
                    stripSingleLimbAndReturn(player, cap, childFoot, footState);
                }
            }

            if (bioOrNative) {
                // Native flesh or bio-prosthetic stripping deals self-harm damage without triggering combat lock.
                int savedLockTicks = cap.getCombatLockTicks();
                long savedCombatLock = cap.getCombatLockUntilGameTime();
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.SURGERY_STRIP_FLESH.get(), SoundSource.PLAYERS, 0.85f, 1.0f);
                player.hurt(player.damageSources().generic(), STRIP_SELF_HARM_HP);
                BodyDamageUtil.hurtBodyPart(player, slot.getBodyPart(), STRIP_SELF_HARM_LIMB);
                cap.setCombatLockTicks(savedLockTicks);
                cap.setCombatLockUntilGameTime(savedCombatLock);
                if (player.isAlive()) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 1));
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0));
                    player.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
                }
            } else {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.SURGERY_STRIP_MECH.get(), SoundSource.PLAYERS, 0.8f, 1.0f);
            }

            PowerAndCoreLogic.recomputePowerState(player, cap);
            syncCapability(player, cap);
            HandLockHandler.syncHandLock(player);
        });
    }

    public void handleRemoveInterface(ServerPlayer player, InterfaceSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasInterface() && !mount.hasOrgan()) {
                return;
            }
            popInterfaceMount(player, cap, slot, mount);
            PowerAndCoreLogic.recomputePowerState(player, cap);
            syncCapability(player, cap);
        });
    }

    public void handleRemoveOrgan(ServerPlayer player, InterfaceSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasOrgan()) {
                return;
            }
            ItemStack oldOrgan = extractMountedOrganForReturn(cap, mount);
            IBodyPartBehavior removedBehavior = BodyModApi.getPartBehavior(oldOrgan);
            if (removedBehavior != null) {
                removedBehavior.onRemoved(player, cap, null, slot, oldOrgan);
            }
            returnStackToPlayer(player, oldOrgan);
            mount.setOrganStack(ItemStack.EMPTY);
            mount.setMaxLocalEnergy(0.0f);
            mount.setLocalEnergy(0.0f);
            mount.setLocalStability(LimbState.DEFAULT_NATIVE_STABILITY);
            PowerAndCoreLogic.recomputePowerState(player, cap);
            syncCapability(player, cap);
        });
    }

    public void handleCareBandage(ServerPlayer player, BodyPartEnum part) {
        if (player == null || part == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            ProstheticSlot primarySlot = resolvePrimarySlot(part);
            LimbTrackType track = primarySlot != null
                    ? cap.getLimbState(primarySlot).getTrackType()
                    : cap.getBodyPartTrack(part);
            if (track == LimbTrackType.MECH_PROSTHETIC) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.mech_limb_no_heal"), true);
                return;
            }
            if (track == LimbTrackType.AMPUTATED) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.amputated_no_heal"), true);
                return;
            }
            IBodyDamageCapability lsoCap = CapabilityUtil.getBodyDamageCapability(player);
            if (lsoCap == null || lsoCap.getBodyPartDamage(part) <= 0.0f) {
                return;
            }
            float healAmount = consumeLowestTierBandageItem(player);
            if (healAmount <= 0.0f) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.no_bandage_item"), true);
                return;
            }
            healAmount *= BioOrganHandler.getBandageHealMultiplier(cap);
            BodyDamageUtil.healBodyPart(player, part, healAmount);
            syncCapability(player, cap);
        });
    }

    public void handleCareStabilize(ServerPlayer player, ProstheticSlot slot, InterfaceSlot interfaceSlot) {
        if (player == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
            float serumGain = GrowthFormulaHelper.computeScaledEffect(35.0f, 0.40f, 0.20f, cap, bioSU, 0.0f);

            if (slot != null) {
                LimbState limb = cap.getLimbState(slot);
                if (limb.getTrackType() == LimbTrackType.BIO_PROSTHETIC && limb.getStability() < 100.0f) {
                    if (consumeOneBioStabilizer(player)) {
                        limb.setStability(limb.getStability() + serumGain);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.65f, 1.15f);
                        syncCapability(player, cap);
                        return;
                    }
                    float nutrientGain = BiomancyIntegrationBridge.consumeOneNutrient(player);
                    if (nutrientGain > 0.0f) {
                        limb.setStability(limb.getStability() + nutrientGain);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                ModSounds.SURGERY_INSTALL_BIO.get(), SoundSource.PLAYERS, 0.65f, 1.1f);
                        syncCapability(player, cap);
                        return;
                    }
                    if (!PowerAndCoreLogic.trySynergizeBioStability(player, cap, slot, 15.0f, 2)) {
                        player.displayClientMessage(Component.translatable("message.lsobodymod.stabilize_failed"), true);
                        return;
                    }
                    syncCapability(player, cap);
                    return;
                }
            }

            if (interfaceSlot != null) {
                OrganMountState mount = cap.getOrganMount(interfaceSlot);
                if (mount.hasOrgan()
                        && mount.getOrganStack().is(ModTags.Items.ORGANS_BIO)
                        && mount.getLocalStability() < 100.0f) {
                    if (consumeOneBioStabilizer(player)) {
                        mount.setLocalStability(mount.getLocalStability() + serumGain);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.65f, 1.15f);
                        syncCapability(player, cap);
                        return;
                    }
                    float nutrientGain = BiomancyIntegrationBridge.consumeOneNutrient(player);
                    if (nutrientGain > 0.0f) {
                        mount.setLocalStability(mount.getLocalStability() + nutrientGain);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                ModSounds.SURGERY_INSTALL_BIO.get(), SoundSource.PLAYERS, 0.65f, 1.1f);
                        syncCapability(player, cap);
                        return;
                    }
                    float bioEfficiency = PowerAndCoreLogic.getBioCoreEfficiency(cap);
                    IBiomassBridge bridge = BiomassBridgeRegistry.get();
                    if (bioEfficiency <= 0.0f || !bridge.isFungified(player) || !bridge.consumeBiomass(player, 2)) {
                        player.displayClientMessage(Component.translatable("message.lsobodymod.stabilize_failed"), true);
                        return;
                    }
                    mount.setLocalStability(mount.getLocalStability() + 15.0f * bioEfficiency);
                    syncCapability(player, cap);
                    return;
                }
            }

            player.displayClientMessage(Component.translatable("message.lsobodymod.not_bio_prosthetic"), true);
        });
    }

    private boolean consumeOneBioStabilizer(ServerPlayer player) {
        ItemStack carried = getCarried();
        if (BioStabilizerSerumItem.isStabilizer(carried)) {
            ItemStack remainder = BioStabilizerSerumItem.getContainerRemainder(carried);
            carried.shrink(1);
            if (carried.isEmpty() && !remainder.isEmpty()) {
                setCarried(remainder);
            } else {
                setCarried(carried);
                if (!remainder.isEmpty()) {
                    returnStackToPlayer(player, remainder);
                }
            }
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (BioStabilizerSerumItem.isStabilizer(stack)) {
                ItemStack remainder = BioStabilizerSerumItem.getContainerRemainder(stack);
                stack.shrink(1);
                if (!remainder.isEmpty()) {
                    returnStackToPlayer(player, remainder);
                }
                inv.setChanged();
                return true;
            }
        }
        return false;
    }

    public void handleCareWrenchRepair(ServerPlayer player, ProstheticSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            if (cap.getWrenchRepairCooldownTicks() > 0) {
                return;
            }
            LimbState limb = cap.getLimbState(slot);
            if (limb.getTrackType() != LimbTrackType.MECH_PROSTHETIC) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.not_mech_prosthetic"), true);
                return;
            }
            if (!hasWrench(player)) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.wrench_required"), true);
                return;
            }
            if (limb.getMaxStructuralDurability() <= 0.0f
                    || limb.getStructuralDurability() >= limb.getMaxStructuralDurability()) {
                return;
            }
            float repairAmount;
            if (consumeOneItem(player, Items.IRON_INGOT)) {
                repairAmount = 30.0f;
            } else if (damageWrench(player, 1)) {
                repairAmount = 15.0f;
            } else if (hasUnbreakableWrench(player)) {
                player.causeFoodExhaustion(2.0f);
                repairAmount = 15.0f;
            } else {
                player.displayClientMessage(Component.translatable("message.lsobodymod.wrench_or_ingot_required"), true);
                return;
            }
            cap.setWrenchRepairCooldownTicks((int) WRENCH_REPAIR_COOLDOWN_TICKS);
            cap.setLastWrenchRepairTick(player.level().getGameTime());
            limb.setStructuralDurability(limb.getStructuralDurability() + repairAmount);
            syncCapability(player, cap);
        });
    }

    public void handleCareRecharge(ServerPlayer player, ProstheticSlot prostheticSlot, InterfaceSlot interfaceSlot) {
        if (player == null) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            boolean recharged = false;
            boolean triedRecharge = false;

            if (prostheticSlot != null) {
                LimbState limb = cap.getLimbState(prostheticSlot);
                if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC
                        && limb.getMaxEnergy() > 0.0f
                        && limb.getEnergy() < limb.getMaxEnergy()) {
                    triedRecharge = true;
                    float needed = limb.getMaxEnergy() - limb.getEnergy();
                    float transfer = Math.min(20.0f, needed);
                    float availableCore = PowerAndCoreLogic.getEffectiveAvailablePower(cap, null);
                    if (availableCore >= 1.0f) {
                        float draw = Math.min(transfer, availableCore);
                        if (PowerAndCoreLogic.consumePower(cap, null, draw)) {
                            limb.setEnergy(limb.getEnergy() + draw);
                            recharged = true;
                        }
                    }
                    if (!recharged && consumeOneItem(player, Items.REDSTONE)) {
                        limb.setEnergy(limb.getEnergy() + Math.min(25.0f, needed));
                        recharged = true;
                    }
                }
            }

            if (!recharged && interfaceSlot != null) {
                OrganMountState mount = cap.getOrganMount(interfaceSlot);
                if (mount.hasOrgan() && mount.getMaxLocalEnergy() > 0.0f && mount.getLocalEnergy() < mount.getMaxLocalEnergy()) {
                    triedRecharge = true;
                    if (consumeOneItem(player, Items.REDSTONE)) {
                        mount.setLocalEnergy(mount.getLocalEnergy() + 25.0f);
                        recharged = true;
                    }
                }
            }

            if (recharged) {
                syncCapability(player, cap);
            } else if (triedRecharge) {
                player.displayClientMessage(Component.translatable("message.lsobodymod.no_power_source"), true);
            }
        });
    }

    /**
     * Handles clicking the 4th Energy/Status box in {@code PlayerLimbsScreen} with a carried item
     * to feed fuel to {@link FurnaceCoreItem}, fill/drain fluid for {@link CopperFluidSacItem},
     * or transfer air/energy to {@link PneumaticCoreItem} without opening an extra GUI.
     */
    public void handleFeedOrganResource(ServerPlayer player, InterfaceSlot slot) {
        if (player == null || slot == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            if (checkCombatLocked(player, cap)) {
                return;
            }
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasOrgan()) {
                return;
            }
            ItemStack organ = mount.getOrganStack();

            // 1. Furnace Core / Side Furnace Core fuel feeding
            if (organ.getItem() instanceof FurnaceCoreItem) {
                PowerAndCoreLogic.recomputePowerState(player, cap);
                if (mount.getLocalEnergy() >= mount.getMaxLocalEnergy() - 0.1f) {
                    return;
                }
                FuelHelper.FuelFeedResult feed = FuelHelper.tryExtractFuelFromStack(carried);
                if (!feed.consumed()) {
                    return;
                }
                if (feed.replaceWholeStack()) {
                    setCarried(feed.remainderStack());
                } else {
                    carried.shrink(1);
                    if (carried.isEmpty() && !feed.remainderStack().isEmpty()) {
                        setCarried(feed.remainderStack());
                    } else {
                        setCarried(carried);
                        if (!feed.remainderStack().isEmpty()) {
                            returnStackToPlayer(player, feed.remainderStack());
                        }
                    }
                }
                mount.setLocalEnergy(mount.getLocalEnergy() + feed.energyUnits());
                cap.setFuelBurnTicks(Math.min(600, cap.getFuelBurnTicks() + 100));
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.55f, 1.05f);
                PowerAndCoreLogic.recomputePowerState(player, cap);
                syncCapability(player, cap);
                return;
            }

            // 2. Copper Fluid Sac fluid fill / drain
            if (organ.getItem() instanceof CopperFluidSacItem) {
                FluidSacHandler.GuiFluidFeedResult res = FluidSacHandler.handleGuiFluidInteract(player, cap, carried);
                if (res.changed()) {
                    setCarried(res.updatedCarried());
                    if (!res.extraRemainder().isEmpty()) {
                        returnStackToPlayer(player, res.extraRemainder());
                    }
                    syncCapability(player, cap);
                }
                return;
            }

            // 3. Pneumatic Core air/redstone charging
            if (organ.getItem() instanceof PneumaticCoreItem) {
                PowerAndCoreLogic.recomputePowerState(player, cap);
                boolean updated = false;
                if (com.lsobodymod.compat.create.CreateIntegrationBridge.isBacktankStack(carried)
                        && carried.hasTag() && carried.getTag() != null && carried.getTag().contains("Air")) {
                    float availAir = carried.getTag().getFloat("Air");
                    if (Float.isFinite(availAir) && availAir > 0.0f) {
                        float needAir = Math.max(0.0f, cap.getMaxAirBuffer() - cap.getAirBuffer());
                        float needEnergy = Math.max(0.0f, mount.getMaxLocalEnergy() - mount.getLocalEnergy());
                        float take = Math.min(availAir, Math.max(needAir / 4.0f, needEnergy / 4.0f));
                        if (take > 0.1f) {
                            carried.getTag().putFloat("Air", Math.max(0.0f, availAir - take));
                            setCarried(carried);
                            broadcastChanges();
                            mount.setLocalEnergy(mount.getLocalEnergy() + take * 4.0f);
                            cap.setAirBuffer(cap.getAirBuffer() + take * 4.0f);
                            updated = true;
                        }
                    }
                } else if (carried.is(Items.REDSTONE)
                        && (mount.getLocalEnergy() < mount.getMaxLocalEnergy() || cap.getAirBuffer() < cap.getMaxAirBuffer())) {
                    carried.shrink(1);
                    setCarried(carried);
                    mount.setLocalEnergy(mount.getLocalEnergy() + 30.0f);
                    cap.setAirBuffer(cap.getAirBuffer() + 25.0f);
                    updated = true;
                }
                if (updated) {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.5f, 1.3f);
                    PowerAndCoreLogic.recomputePowerState(player, cap);
                    syncCapability(player, cap);
                }
                return;
            }

            // 4. Electric Drive Core / Soul-Electric Sub-Core FE charging
            if (organ.getItem() instanceof ElectricCoreItem) {
                PowerAndCoreLogic.recomputePowerState(player, cap);
                int free = Math.max(0, cap.getMaxFeBuffer() - cap.getFeBuffer());
                if (free <= 0) {
                    return;
                }
                int gained = 0;
                IEnergyStorage itemEnergy = carried.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
                if (itemEnergy != null && itemEnergy.canExtract()) {
                    gained = itemEnergy.extractEnergy(Math.min(4000, free), false);
                    if (gained > 0) {
                        setCarried(carried);
                        broadcastChanges();
                    }
                } else if (carried.is(Items.REDSTONE)) {
                    carried.shrink(1);
                    setCarried(carried);
                    gained = 250;
                } else if (carried.is(Items.REDSTONE_BLOCK)) {
                    carried.shrink(1);
                    setCarried(carried);
                    gained = 2500;
                }
                if (gained > 0) {
                    cap.setFeBuffer(cap.getFeBuffer() + gained);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.45f, 1.45f);
                    syncCapability(player, cap);
                }
                return;
            }

            // 5. Bio Organ direct stabilization via carried stabilizer serum / Biomancy serum
            if (organ.is(ModTags.Items.ORGANS_BIO) && BioStabilizerSerumItem.isStabilizer(carried)
                    && mount.getLocalStability() < 100.0f) {
                float bioSU = BioOrganHandler.getBioEquivalentSU(player, cap);
                float gain = GrowthFormulaHelper.computeScaledEffect(35.0f, 0.40f, 0.20f, cap, bioSU, 0.0f);
                ItemStack remainder = BioStabilizerSerumItem.getContainerRemainder(carried);
                carried.shrink(1);
                if (carried.isEmpty() && !remainder.isEmpty()) {
                    setCarried(remainder);
                } else {
                    setCarried(carried);
                    if (!remainder.isEmpty()) {
                        returnStackToPlayer(player, remainder);
                    }
                }
                mount.setLocalStability(mount.getLocalStability() + gain);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.65f, 1.15f);
                syncCapability(player, cap);
                return;
            }

            // 6. Abyssal Maw direct raw-meat / rotten-flesh / Biomancy flesh feeding
            if (organ.is(ModItems.ABYSSAL_MAW.get()) && isAbyssalMawFeed(carried)) {
                carried.shrink(1);
                setCarried(carried);
                player.getFoodData().eat(3, 0.5f);
                mount.setLocalStability(mount.getLocalStability() + 10.0f);
                IBiomassBridge bridge = BiomassBridgeRegistry.get();
                if (bridge.isFungified(player)) {
                    bridge.addBiomass(player, 2);
                }
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.75f, 0.85f);
                syncCapability(player, cap);
            }
        });
    }

    private static boolean isAbyssalMawFeed(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(Items.ROTTEN_FLESH)) {
            return true;
        }
        var food = stack.getFoodProperties(null);
        if (food != null && food.isMeat()) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && "biomancy".equals(key.getNamespace())
                && (key.getPath().contains("flesh") || key.getPath().contains("meat") || key.getPath().contains("nutrient"));
    }

    // --- Helpers ---

    private boolean checkCombatLocked(ServerPlayer player, IBodyModificationCapability cap) {
        if (cap.isInCombatLock()) {
            int ticksLeft = cap.getCombatLockTicks();
            int seconds = Math.max(1, (int) Math.ceil(ticksLeft / 20.0));
            player.displayClientMessage(Component.translatable("message.lsobodymod.combat_locked", seconds), true);
            LSOBodyMod.LOGGER.debug("[PlayerLimbsMenu] Action blocked by combatLockTicks={} for {}", ticksLeft, player.getGameProfile().getName());
            return true;
        }
        return false;
    }

    private void popAllArmInterfaces(ServerPlayer player, IBodyModificationCapability cap, ProstheticSlot armSlot) {
        if (!armSlot.isArm()) {
            return;
        }
        for (InterfaceSlot iSlot : InterfaceSlot.values()) {
            if (iSlot.parentArmSlot() == armSlot) {
                OrganMountState mount = cap.getOrganMount(iSlot);
                if (mount.hasInterface() || mount.hasOrgan()) {
                    popInterfaceMount(player, cap, iSlot, mount);
                }
            }
        }
    }

    private void popIncompatibleBionicInterfaces(ServerPlayer player, IBodyModificationCapability cap, ProstheticSlot armSlot) {
        if (!armSlot.isArm()) {
            return;
        }
        for (InterfaceSlot iSlot : InterfaceSlot.values()) {
            if (iSlot.parentArmSlot() != armSlot) {
                continue;
            }
            OrganMountState mount = cap.getOrganMount(iSlot);
            if (mount.hasInterface()
                    && BodyModificationCapability.resolveInterfaceNature(mount.getInterfaceStack()) == InterfaceNature.BIONIC) {
                popInterfaceMount(player, cap, iSlot, mount);
            }
        }
    }

    private void stripSingleLimbAndReturn(ServerPlayer player, IBodyModificationCapability cap, ProstheticSlot slot, LimbState limb) {
        if (limb.getTrackType() == LimbTrackType.NATIVE_FLESH) {
            ItemStack nativeStack = createNativeLimbStack(slot);
            if (!nativeStack.isEmpty()) {
                IBodyDamageCapability lsoCap = CapabilityUtil.getBodyDamageCapability(player);
                float ratio = lsoCap != null ? lsoCap.getBodyPartHealthRatio(slot.getBodyPart()) : 1.0f;
                ratio = Math.max(0.0f, Math.min(1.0f, ratio));
                nativeStack.getOrCreateTag().putFloat(TAG_STORED_HP_RATIO, ratio);
                returnStackToPlayer(player, nativeStack);
            }
        } else {
            ItemStack stack = limb.getProstheticStack().copy();
            if (!stack.isEmpty()) {
                IBodyPartBehavior removedBehavior = BodyModApi.getPartBehavior(stack);
                if (removedBehavior != null) {
                    removedBehavior.onRemoved(player, cap, slot, null, stack);
                }
                if (limb.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
                    writeMechStateToStack(stack, limb);
                }
                returnStackToPlayer(player, stack);
            }
        }
        limb.setProstheticStack(ItemStack.EMPTY);
        limb.setAmputated(true);
    }

    private static ItemStack createNativeLimbStack(ProstheticSlot slot) {
        if (slot == null) {
            return ItemStack.EMPTY;
        }
        return switch (slot) {
            case LEFT_ARM, RIGHT_ARM -> new ItemStack(ModItems.NATIVE_ARM.get());
            case LEFT_HAND, RIGHT_HAND -> new ItemStack(ModItems.NATIVE_HAND.get());
            case LEFT_LEG, RIGHT_LEG -> new ItemStack(ModItems.NATIVE_LEG.get());
            case LEFT_FOOT, RIGHT_FOOT -> new ItemStack(ModItems.NATIVE_FOOT.get());
        };
    }

    private static void writeMechStateToStack(ItemStack stack, LimbState limb) {
        if (stack.isEmpty()) {
            return;
        }
        if (stack.isDamageableItem() && limb.getMaxStructuralDurability() > 0.0f) {
            float ratio = 1.0f - (limb.getStructuralDurability() / limb.getMaxStructuralDurability());
            int damage = Math.max(0, Math.min(stack.getMaxDamage(), Math.round(stack.getMaxDamage() * ratio)));
            stack.setDamageValue(damage);
        }
        writeStoredFloat(stack, TAG_STORED_DURABILITY, limb.getStructuralDurability());
        writeStoredFloat(stack, TAG_STORED_MAX_DURABILITY, limb.getMaxStructuralDurability());
        writeStoredEnergy(stack, limb.getEnergy());
    }

    private static boolean hasStoredFloat(ItemStack stack, String key) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag() != null && stack.getTag().contains(key);
    }

    private static float readStoredFloat(ItemStack stack, String key, float defaultVal) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return defaultVal;
        }
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(key)) {
            float val = tag.getFloat(key);
            return Float.isNaN(val) || Float.isInfinite(val) ? defaultVal : Math.max(0.0f, val);
        }
        return defaultVal;
    }

    private static void writeStoredFloat(ItemStack stack, String key, float value) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        float safe = (Float.isNaN(value) || Float.isInfinite(value)) ? 0.0f : Math.max(0.0f, value);
        stack.getOrCreateTag().putFloat(key, safe);
    }

    private static float readStoredEnergy(ItemStack stack, float defaultVal) {
        return readStoredFloat(stack, TAG_STORED_ENERGY, defaultVal);
    }

    private static void writeStoredEnergy(ItemStack stack, float energy) {
        writeStoredFloat(stack, TAG_STORED_ENERGY, energy);
    }

    /**
     * Extracts a mounted organ stack for returning to the player, consistently settling
     * local energy, Copper Fluid Sac fluid volume, and Electric Core FE buffer.
     */
    public static ItemStack extractMountedOrganForReturn(IBodyModificationCapability cap, OrganMountState mount) {
        if (mount == null || !mount.hasOrgan()) {
            return ItemStack.EMPTY;
        }
        ItemStack oldOrgan = mount.getOrganStack().copy();
        writeStoredEnergy(oldOrgan, mount.getLocalEnergy());
        if (cap != null) {
            if (oldOrgan.is(ModItems.COPPER_FLUID_SAC.get())) {
                FluidSacHandler.onRemoveFluidSac(cap, oldOrgan);
            } else if (oldOrgan.getItem() instanceof ElectricCoreItem electric) {
                int takeFe = Math.min(cap.getFeBuffer(), electric.getBaseMaxFe());
                ElectricCoreItem.setStoredFe(oldOrgan, takeFe, electric.getBaseMaxFe());
                cap.setFeBuffer(Math.max(0, cap.getFeBuffer() - takeFe));
            }
        }
        return oldOrgan;
    }

    private void popInterfaceMount(ServerPlayer player, IBodyModificationCapability cap, InterfaceSlot slot, OrganMountState mount) {
        if (mount.hasOrgan()) {
            ItemStack oldOrgan = extractMountedOrganForReturn(cap, mount);
            IBodyPartBehavior removedBehavior = BodyModApi.getPartBehavior(oldOrgan);
            if (removedBehavior != null) {
                removedBehavior.onRemoved(player, cap, null, slot, oldOrgan);
            }
            returnStackToPlayer(player, oldOrgan);
        }
        if (mount.hasInterface()) {
            returnStackToPlayer(player, mount.getInterfaceStack().copy());
        }
        mount.clear();
    }

    private void returnStackToPlayer(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty()) {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    private boolean damageWrench(ServerPlayer player, int amount) {
        ItemStack carried = getCarried();
        if (isDamageableWrench(carried)) {
            carried.hurtAndBreak(amount, player, p -> {});
            setCarried(carried);
            broadcastChanges();
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (isDamageableWrench(stack)) {
                stack.hurtAndBreak(amount, player, p -> {});
                inv.setChanged();
                broadcastChanges();
                return true;
            }
        }
        return false;
    }

    private static boolean isDamageableWrench(ItemStack stack) {
        return isWrench(stack) && stack.isDamageableItem() && stack.getDamageValue() < stack.getMaxDamage();
    }

    private boolean hasUnbreakableWrench(Player player) {
        if (isUnbreakableWrench(getCarried()) || isUnbreakableWrench(player.getMainHandItem()) || isUnbreakableWrench(player.getOffhandItem())) {
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isUnbreakableWrench(inv.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isUnbreakableWrench(ItemStack stack) {
        return isWrench(stack) && !stack.isDamageableItem();
    }

    private boolean hasWrench(Player player) {
        if (isWrench(getCarried()) || isWrench(player.getMainHandItem()) || isWrench(player.getOffhandItem())) {
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isWrench(inv.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWrench(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(FORGE_WRENCH_TAG)) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.getPath().contains("wrench");
    }

    private static float consumeLowestTierBandageItem(Player player) {
        Inventory inv = player.getInventory();
        int bestSlot = -1;
        float bestHeal = Float.MAX_VALUE;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BodyHealingItem) {
                ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
                JsonHealingConsumable data = key != null ? BodyDamageDataManager.getHealingItem(key) : null;
                float healVal = (data != null && data.healingValue > 0.0f) ? data.healingValue : 4.0f;
                if (healVal < bestHeal) {
                    bestHeal = healVal;
                    bestSlot = i;
                }
            }
        }
        if (bestSlot >= 0) {
            inv.getItem(bestSlot).shrink(1);
            inv.setChanged();
            return bestHeal;
        }
        return 0.0f;
    }

    private static boolean consumeOneItem(Player player, Item item) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                stack.shrink(1);
                inv.setChanged();
                return true;
            }
        }
        return false;
    }

    private static ProstheticSlot resolvePrimarySlot(BodyPartEnum part) {
        if (part == null) {
            return null;
        }
        return switch (part) {
            case LEFT_ARM -> ProstheticSlot.LEFT_ARM;
            case RIGHT_ARM -> ProstheticSlot.RIGHT_ARM;
            case LEFT_LEG -> ProstheticSlot.LEFT_LEG;
            case RIGHT_LEG -> ProstheticSlot.RIGHT_LEG;
            case LEFT_FOOT -> ProstheticSlot.LEFT_FOOT;
            case RIGHT_FOOT -> ProstheticSlot.RIGHT_FOOT;
            default -> null;
        };
    }

    public static void syncCapability(ServerPlayer player, IBodyModificationCapability cap) {
        ModNetwork.sendToTrackingAndSelf(player, new SyncBodyModificationPacket(player.getId(), cap.serializeNBT()));
        cap.setDirty(false);
    }
}
