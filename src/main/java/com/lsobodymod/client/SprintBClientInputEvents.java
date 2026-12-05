package com.lsobodymod.client;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.logic.FluidSacHandler;
import com.lsobodymod.logic.FuelHelper;
import com.lsobodymod.logic.LimbMobilityHandler;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.SprintBLimbOrganHandler;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.MovementContextPacket;
import com.lsobodymod.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side contextual vanilla input detector (zero new keybinds):
 * detects mid-air Spacebar rising edges for {@code pneumatic_leap_leg} double-jump
 * and water/sneak+jump or sprint+jump fluid jet dashes for {@code fluid_turbine_foot}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SprintBClientInputEvents {
    private static boolean wasJumpDown = false;
    private static int airTicks = 0;
    private static boolean usedDoubleJump = false;
    private static int clientJetCooldown = 0;

    private SprintBClientInputEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive()) {
            wasJumpDown = false;
            airTicks = 0;
            usedDoubleJump = false;
            clientJetCooldown = 0;
            return;
        }

        if (clientJetCooldown > 0) {
            clientJetCooldown--;
        }

        if (player.onGround() || player.onClimbable() || player.isPassenger()) {
            airTicks = 0;
            usedDoubleJump = false;
        } else {
            airTicks++;
        }

        boolean jumpDown = mc.options.keyJump.isDown();
        boolean jumpJustPressed = jumpDown && !wasJumpDown;
        wasJumpDown = jumpDown;

        if (!jumpJustPressed
                || mc.screen != null
                || player.isSpectator()
                || player.getAbilities().flying
                || player.isPassenger()
                || LimbMobilityHandler.mustCrawl(player)) {
            return;
        }

        IBodyModificationCapability cap = BodyModificationProvider.get(player).resolve().orElse(null);
        if (cap == null) {
            return;
        }

        int leapCount = SprintBLimbOrganHandler.countFunctionalLimbItem(player, cap, ModItems.PNEUMATIC_LEAP_LEG.get(), true);
        int turbineCount = SprintBLimbOrganHandler.countFunctionalLimbItem(player, cap, ModItems.FLUID_TURBINE_FOOT.get(), true);

        boolean hasLeapFuel = leapCount > 0 && (cap.getAirBuffer() >= 4.0f
                || PowerAndCoreLogic.getEffectiveAvailablePower(cap, null) >= 6.0f
                || PowerAndCoreLogic.getAvailableSU(player, cap) > 0.0f);

        FluidStack sacFluid = FluidSacHandler.getImplantedFluid(cap);
        boolean hasTurbineMedium = turbineCount > 0 && (player.isInWater()
                || (FuelHelper.isCombustibleFluid(sacFluid) && sacFluid.getAmount() >= 25)
                || (FluidSacHandler.isPlainWater(sacFluid) && sacFluid.getAmount() >= 50));

        // 1. Fluid Turbine Foot jet dash (in water, or Sneak+Jump mid-air, or Sprint+Jump when no leap leg / already double-jumped)
        boolean turbineContext = player.isInWater()
                || (!player.onGround() && airTicks >= 2 && (player.isShiftKeyDown()
                || ((!hasLeapFuel || usedDoubleJump) && player.isSprinting())));
        if (hasTurbineMedium && clientJetCooldown <= 0 && turbineContext) {
            clientJetCooldown = 25;
            Vec3 dash = SprintBLimbOrganHandler.computeTurbineDashVelocity(player, cap, turbineCount, sacFluid);
            player.setDeltaMovement(dash);
            ModNetwork.sendToServer(new MovementContextPacket(MovementContextPacket.Action.TURBINE_JET_DASH));
            return;
        }

        // 2. Pneumatic Leap Leg mid-air double jump
        if (hasLeapFuel && !usedDoubleJump && !player.onGround() && !player.isInWater() && !player.isInLava() && airTicks >= 3) {
            usedDoubleJump = true;
            Vec3 jumpVec = SprintBLimbOrganHandler.computeDoubleJumpVelocity(player, cap, leapCount);
            player.setDeltaMovement(jumpVec);
            ModNetwork.sendToServer(new MovementContextPacket(MovementContextPacket.Action.AIR_DOUBLE_JUMP));
        }
    }
}
