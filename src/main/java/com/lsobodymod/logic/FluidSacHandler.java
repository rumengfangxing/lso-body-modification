package com.lsobodymod.logic;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.item.CopperFluidSacItem;
import com.lsobodymod.menu.PlayerLimbsMenu;
import com.lsobodymod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages the implanted {@code copper_fluid_sac} abdomen organ:
 * <ul>
 *     <li>Bi-directional fluid NBT sync between {@code cap.abdomenFluidTag} and the mounted item</li>
 *     <li>10-tick throttled Create {@code create:spout} overhead extraction via {@link Direction#UP}</li>
 *     <li>Passive effects (zero thirst logic): water extinguish + thermal cooling, milk/honey debuff cleanse,
 *     low-HP potion auto-injection, and lava/diesel auto-feeding for furnace cores</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FluidSacHandler {
    private static final ResourceLocation CREATE_SPOUT_TYPE = new ResourceLocation("create", "spout");
    private static final int SPOUT_DRAIN_PER_STEP_MB = 250;
    private static final long POTION_INJECT_COOLDOWN_TICKS = 100L;

    private static final Map<UUID, Long> LAST_POTION_INJECT_TICK = new ConcurrentHashMap<>();

    private FluidSacHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            LAST_POTION_INJECT_TICK.remove(event.getEntity().getUUID());
        }
    }

    @Nullable
    public static InterfaceSlot findActiveFluidSacSlot(IBodyModificationCapability cap) {
        if (cap == null) {
            return null;
        }
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.isActive() && mount.getOrganStack().is(ModItems.COPPER_FLUID_SAC.get())) {
                return slot;
            }
        }
        return null;
    }

    public static int getDynamicMaxMb(@Nullable Player player, IBodyModificationCapability cap) {
        if (cap == null) {
            return CopperFluidSacItem.ITEM_CAPACITY_MB;
        }
        float availSU = PowerAndCoreLogic.getAvailableSU(player, cap);
        float upkeepSU = PowerAndCoreLogic.getUpkeepSU(cap);
        float scaled = GrowthFormulaHelper.computeScaledCapacity(
                CopperFluidSacItem.ITEM_CAPACITY_MB, 0.50f, 0.50f, cap, availSU, upkeepSU
        );
        return Math.max(CopperFluidSacItem.ITEM_CAPACITY_MB, Math.round(scaled));
    }

    public static FluidStack getImplantedFluid(IBodyModificationCapability cap) {
        if (cap == null) {
            return FluidStack.EMPTY;
        }
        CompoundTag tag = cap.getAbdomenFluidTag();
        if (tag.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return FluidStack.loadFluidStackFromNBT(tag);
    }

    public static void setImplantedFluid(IBodyModificationCapability cap, FluidStack fluid) {
        if (cap == null) {
            return;
        }
        if (fluid == null || fluid.isEmpty()) {
            cap.setAbdomenFluidTag(new CompoundTag());
        } else {
            CompoundTag tag = new CompoundTag();
            fluid.writeToNBT(tag);
            cap.setAbdomenFluidTag(tag);
        }
        // Mirror onto mounted CopperFluidSacItem stack so item tooltip & removal remain consistent.
        for (InterfaceSlot slot : new InterfaceSlot[]{InterfaceSlot.LEFT_ABDOMEN, InterfaceSlot.RIGHT_ABDOMEN}) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (mount.hasOrgan() && mount.getOrganStack().is(ModItems.COPPER_FLUID_SAC.get())) {
                CopperFluidSacItem.setStoredFluid(mount.getOrganStack(), fluid != null ? fluid.copy() : FluidStack.EMPTY);
            }
        }
        cap.markDirty();
    }

    public static void onInstallFluidSac(IBodyModificationCapability cap, ItemStack sacStack) {
        if (cap == null || sacStack == null || !sacStack.is(ModItems.COPPER_FLUID_SAC.get())) {
            return;
        }
        FluidStack itemFluid = CopperFluidSacItem.getStoredFluid(sacStack);
        setImplantedFluid(cap, itemFluid);
    }

    public static void onRemoveFluidSac(IBodyModificationCapability cap, ItemStack returningSacStack) {
        if (cap == null || returningSacStack == null || !returningSacStack.is(ModItems.COPPER_FLUID_SAC.get())) {
            return;
        }
        FluidStack implanted = getImplantedFluid(cap);
        if (!implanted.isEmpty()) {
            FluidStack clamped = implanted.copy();
            if (clamped.getAmount() > CopperFluidSacItem.ITEM_CAPACITY_MB) {
                clamped.setAmount(CopperFluidSacItem.ITEM_CAPACITY_MB);
            }
            CopperFluidSacItem.setStoredFluid(returningSacStack, clamped);
        } else {
            CopperFluidSacItem.setStoredFluid(returningSacStack, FluidStack.EMPTY);
        }
        cap.setAbdomenFluidTag(new CompoundTag());
        cap.markDirty();
    }

    public static int fillImplanted(@Nullable Player player, IBodyModificationCapability cap, FluidStack resource, boolean execute) {
        if (cap == null || resource == null || resource.isEmpty() || findActiveFluidSacSlot(cap) == null) {
            return 0;
        }
        int maxMb = getDynamicMaxMb(player, cap);
        FluidStack current = getImplantedFluid(cap);
        if (current.isEmpty()) {
            int accepted = Math.min(maxMb, resource.getAmount());
            if (execute && accepted > 0) {
                FluidStack next = resource.copy();
                next.setAmount(accepted);
                setImplantedFluid(cap, next);
            }
            return accepted;
        }
        if (!current.isFluidEqual(resource)) {
            return 0;
        }
        int free = Math.max(0, maxMb - current.getAmount());
        int accepted = Math.min(free, resource.getAmount());
        if (execute && accepted > 0) {
            FluidStack next = current.copy();
            next.grow(accepted);
            setImplantedFluid(cap, next);
        }
        return accepted;
    }

    public static FluidStack drainImplanted(IBodyModificationCapability cap, int maxDrainMb, boolean execute) {
        if (cap == null || maxDrainMb <= 0 || findActiveFluidSacSlot(cap) == null) {
            return FluidStack.EMPTY;
        }
        FluidStack current = getImplantedFluid(cap);
        if (current.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int drainedAmt = Math.min(current.getAmount(), maxDrainMb);
        FluidStack drained = current.copy();
        drained.setAmount(drainedAmt);
        if (execute) {
            int remaining = current.getAmount() - drainedAmt;
            if (remaining <= 0) {
                setImplantedFluid(cap, FluidStack.EMPTY);
            } else {
                FluidStack next = current.copy();
                next.setAmount(remaining);
                setImplantedFluid(cap, next);
            }
        }
        return drained;
    }

    public static boolean isPlainWater(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty() || !fluid.getFluid().isSame(Fluids.WATER)) {
            return false;
        }
        CompoundTag tag = fluid.getTag();
        if (tag == null) {
            return true;
        }
        return !tag.contains("Potion")
                && !tag.contains("CustomPotionEffects")
                && !tag.getBoolean("lsobodymod_honey")
                && !tag.getBoolean("lsobodymod_milk");
    }

    public static boolean isCleansingFluid(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        CompoundTag tag = fluid.getTag();
        if (tag != null && (tag.getBoolean("lsobodymod_honey") || tag.getBoolean("lsobodymod_milk"))) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
        if (key == null) {
            return false;
        }
        String path = key.getPath().toLowerCase(Locale.ROOT);
        return path.contains("milk") || path.contains("honey");
    }

    public static boolean isPotionFluid(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return false;
        }
        CompoundTag tag = fluid.getTag();
        if (tag != null && (tag.contains("Potion") || tag.contains("CustomPotionEffects"))) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
        return key != null && key.getPath().toLowerCase(Locale.ROOT).contains("potion");
    }

    public static boolean hasActiveCoolingWater(IBodyModificationCapability cap) {
        if (cap == null || findActiveFluidSacSlot(cap) == null) {
            return false;
        }
        FluidStack fluid = getImplantedFluid(cap);
        return isPlainWater(fluid) && fluid.getAmount() >= 20;
    }

    /**
     * Automatically drains up to 100 mB of combustible fluid (lava/diesel/fuel) from the
     * implanted fluid sac to feed an active furnace core or side furnace core.
     *
     * @return energy units restored (&gt; 0 if refueled)
     */
    public static float tryAutoFeedFurnaceCore(IBodyModificationCapability cap, OrganMountState furnaceMount) {
        if (cap == null || furnaceMount == null || !furnaceMount.isActive() || findActiveFluidSacSlot(cap) == null) {
            return 0.0f;
        }
        FluidStack current = getImplantedFluid(cap);
        if (!FuelHelper.isCombustibleFluid(current)) {
            return 0.0f;
        }
        float energyPerMb = FuelHelper.getFluidEnergyPerMb(current);
        if (energyPerMb <= 0.0f) {
            return 0.0f;
        }
        float missingEnergy = furnaceMount.getMaxLocalEnergy() - furnaceMount.getLocalEnergy();
        if (missingEnergy <= 1.0f) {
            return 0.0f;
        }
        int neededMb = Math.max(10, Math.min(100, (int) Math.ceil(missingEnergy / energyPerMb)));
        FluidStack drained = drainImplanted(cap, neededMb, true);
        if (drained.isEmpty()) {
            return 0.0f;
        }
        float gained = drained.getAmount() * energyPerMb;
        furnaceMount.setLocalEnergy(furnaceMount.getLocalEnergy() + gained);
        cap.markDirty();
        return gained;
    }

    public record GuiFluidFeedResult(boolean changed, ItemStack updatedCarried, ItemStack extraRemainder) {
        public static final GuiFluidFeedResult NONE = new GuiFluidFeedResult(false, ItemStack.EMPTY, ItemStack.EMPTY);
    }

    /**
     * Handles clicking the 4th GUI status box while holding a bucket, potion, honey bottle, or fluid container
     * with an implanted {@code copper_fluid_sac} selected.
     */
    public static GuiFluidFeedResult handleGuiFluidInteract(ServerPlayer player,
                                                            IBodyModificationCapability cap,
                                                            ItemStack carried) {
        if (player == null || cap == null || carried == null || carried.isEmpty() || findActiveFluidSacSlot(cap) == null) {
            return GuiFluidFeedResult.NONE;
        }

        // 1. Special vanilla containers (Potion / Honey Bottle / Milk Bucket)
        CopperFluidSacItem.SpecialFluidExtract special = CopperFluidSacItem.tryExtractSpecialContainer(carried);
        if (special.matched()) {
            int sim = fillImplanted(player, cap, special.fluid(), false);
            if (sim >= special.fluid().getAmount()) {
                fillImplanted(player, cap, special.fluid(), true);
                ItemStack nextCarried = carried.copy();
                nextCarried.shrink(1);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.6f, 1.0f);
                if (nextCarried.isEmpty()) {
                    return new GuiFluidFeedResult(true, special.remainder(), ItemStack.EMPTY);
                }
                return new GuiFluidFeedResult(true, nextCarried, special.remainder());
            }
            return GuiFluidFeedResult.NONE;
        }

        // 2. Standard Forge IFluidHandlerItem (buckets, tanks)
        ItemStack singleCopy = carried.copyWithCount(1);
        IFluidHandlerItem itemHandler = singleCopy.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElse(null);
        if (itemHandler == null) {
            return GuiFluidFeedResult.NONE;
        }

        // Fill sac from carried container
        FluidStack simDrain = itemHandler.drain(getDynamicMaxMb(player, cap), IFluidHandler.FluidAction.SIMULATE);
        if (!simDrain.isEmpty()) {
            int canAccept = fillImplanted(player, cap, simDrain, false);
            if (canAccept > 0) {
                FluidStack drained = itemHandler.drain(canAccept, IFluidHandler.FluidAction.EXECUTE);
                if (!drained.isEmpty()) {
                    fillImplanted(player, cap, drained, true);
                    ItemStack nextCarried = carried.copy();
                    nextCarried.shrink(1);
                    ItemStack container = itemHandler.getContainer();
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.6f, 1.0f);
                    if (nextCarried.isEmpty()) {
                        return new GuiFluidFeedResult(true, container, ItemStack.EMPTY);
                    }
                    return new GuiFluidFeedResult(true, nextCarried, container);
                }
            }
        }

        // Drain sac into empty carried container
        FluidStack implanted = getImplantedFluid(cap);
        if (!implanted.isEmpty()) {
            int canContainerAccept = itemHandler.fill(implanted.copy(), IFluidHandler.FluidAction.SIMULATE);
            if (canContainerAccept > 0) {
                FluidStack drainedFromSac = drainImplanted(cap, canContainerAccept, true);
                if (!drainedFromSac.isEmpty()) {
                    itemHandler.fill(drainedFromSac, IFluidHandler.FluidAction.EXECUTE);
                    ItemStack nextCarried = carried.copy();
                    nextCarried.shrink(1);
                    ItemStack container = itemHandler.getContainer();
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.6f, 1.0f);
                    if (nextCarried.isEmpty()) {
                        return new GuiFluidFeedResult(true, container, ItemStack.EMPTY);
                    }
                    return new GuiFluidFeedResult(true, nextCarried, container);
                }
            }
        }

        return GuiFluidFeedResult.NONE;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        boolean doSpoutCheck = (player.tickCount % 10 == 0);
        boolean doPassiveTick = (player.tickCount % 20 == 0);
        if (!doSpoutCheck && !doPassiveTick) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null || findActiveFluidSacSlot(cap) == null) {
            return;
        }

        boolean changed = false;

        // 10-tick throttled overhead Create Spout direct extraction
        if (doSpoutCheck) {
            if (tryExtractFromOverheadSpout(player, cap)) {
                changed = true;
            }
        }

        // 20-tick passive implanted fluid effects (no LSO thirst logic!)
        if (doPassiveTick) {
            if (tickImplantedFluidEffects(player, cap)) {
                changed = true;
            }
        }

        if (changed) {
            PlayerLimbsMenu.syncCapability(player, cap);
        }
    }

    private static boolean tryExtractFromOverheadSpout(ServerPlayer player, IBodyModificationCapability cap) {
        int maxMb = getDynamicMaxMb(player, cap);
        FluidStack current = getImplantedFluid(cap);
        int free = maxMb - current.getAmount();
        if (free <= 0) {
            return false;
        }

        Level level = player.level();
        BlockPos feetPos = player.blockPosition();
        for (int dy = 1; dy <= 3; dy++) {
            BlockPos checkPos = feetPos.above(dy);
            BlockEntity be = level.getBlockEntity(checkPos);
            if (be == null) {
                continue;
            }
            ResourceLocation beType = ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.getType());
            if (!CREATE_SPOUT_TYPE.equals(beType)) {
                continue;
            }
            // IMPORTANT: Create 6.0.8 SpoutBlockEntity returns empty for Direction.DOWN; query Direction.UP.
            IFluidHandler spoutHandler = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).resolve().orElse(null);
            if (spoutHandler == null) {
                continue;
            }
            int want = Math.min(SPOUT_DRAIN_PER_STEP_MB, free);
            FluidStack sim = current.isEmpty()
                    ? spoutHandler.drain(want, IFluidHandler.FluidAction.SIMULATE)
                    : spoutHandler.drain(new FluidStack(current, want), IFluidHandler.FluidAction.SIMULATE);
            if (sim.isEmpty()) {
                continue;
            }
            int canAccept = fillImplanted(player, cap, sim, false);
            if (canAccept <= 0) {
                continue;
            }
            FluidStack drained = current.isEmpty()
                    ? spoutHandler.drain(canAccept, IFluidHandler.FluidAction.EXECUTE)
                    : spoutHandler.drain(new FluidStack(current, canAccept), IFluidHandler.FluidAction.EXECUTE);
            if (!drained.isEmpty()) {
                fillImplanted(player, cap, drained, true);
                be.setChanged();
                level.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
                        SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.35f, 1.2f);
                return true;
            }
        }
        return false;
    }

    private static boolean tickImplantedFluidEffects(ServerPlayer player, IBodyModificationCapability cap) {
        FluidStack current = getImplantedFluid(cap);
        if (current.isEmpty()) {
            return false;
        }

        // 1. Water: auto-extinguish fire (+ slow evaporative drain when player is hot/burning)
        if (isPlainWater(current)) {
            if (player.isOnFire() && current.getAmount() >= 100) {
                drainImplanted(cap, 100, true);
                player.clearFire();
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 1.0f);
                return true;
            }
            // Mild water consumption when heat cooling is actively working in hot biomes or furnace load
            if (player.tickCount % 40 == 0 && (cap.getFuelBurnTicks() > 0 || player.level().getBiome(player.blockPosition()).value().getBaseTemperature() >= 1.5f)
                    && current.getAmount() >= 5) {
                drainImplanted(cap, 5, true);
                return true;
            }
            return false;
        }

        // 2. Milk / Honey: automatically cleanse harmful status effects
        if (isCleansingFluid(current) && current.getAmount() >= 250) {
            List<MobEffectInstance> harmful = new ArrayList<>();
            for (MobEffectInstance inst : player.getActiveEffects()) {
                if (!inst.getEffect().isBeneficial()) {
                    harmful.add(inst);
                }
            }
            if (!harmful.isEmpty()) {
                player.removeEffect(harmful.get(0).getEffect());
                drainImplanted(cap, 250, true);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 0.6f, 1.1f);
                return true;
            }
            return false;
        }

        // 3. Potion Fluid: auto-inject when HP < 40%
        if (isPotionFluid(current) && current.getAmount() >= 250) {
            if (player.getHealth() < player.getMaxHealth() * 0.40f) {
                long now = player.level().getGameTime();
                Long last = LAST_POTION_INJECT_TICK.get(player.getUUID());
                if (last == null || now - last >= POTION_INJECT_COOLDOWN_TICKS) {
                    List<MobEffectInstance> effects = PotionUtils.getAllEffects(current.getTag());
                    if (!effects.isEmpty()) {
                        float gMod = GrowthFormulaHelper.getModDepthFactor(cap);
                        float durScale = 1.0f + 0.30f * gMod;
                        for (MobEffectInstance eff : effects) {
                            if (eff.getEffect().isInstantenous()) {
                                eff.getEffect().applyInstantenousEffect(player, player, player, eff.getAmplifier(), 1.0);
                            } else {
                                int scaledDur = Math.max(20, Math.round(eff.getDuration() * durScale));
                                player.addEffect(new MobEffectInstance(
                                        eff.getEffect(), scaledDur, eff.getAmplifier(),
                                        eff.isAmbient(), eff.isVisible(), eff.showIcon()
                                ));
                            }
                        }
                        LAST_POTION_INJECT_TICK.put(player.getUUID(), now);
                        drainImplanted(cap, 250, true);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.7f, 1.15f);
                        return true;
                    }
                }
            }
        }

        return false;
    }
}
