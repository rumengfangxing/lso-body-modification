package com.lsobodymod;

import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.capability.CapabilityEvents;
import com.lsobodymod.compat.create.CreateIntegrationBridge;
import com.lsobodymod.compat.lso.LsoTemperatureBridge;
import com.lsobodymod.item.EngineeringEyeItem;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.menu.ModMenus;
import com.lsobodymod.registry.ModAttributes;
import com.lsobodymod.registry.ModCreativeTabs;
import com.lsobodymod.registry.ModItems;
import com.lsobodymod.registry.ModParticles;
import com.lsobodymod.registry.ModRecipes;
import com.lsobodymod.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import software.bernie.geckolib.GeckoLib;

@Mod(LSOBodyMod.MODID)
public class LSOBodyMod {
    public static final String MODID = "lsobodymod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public LSOBodyMod(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        ModItems.init();
        ITEMS.register(modEventBus);
        ModAttributes.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModParticles.register(modEventBus);
        ModSounds.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModMenus.register(modEventBus);
        LsoTemperatureBridge.register(modEventBus);
        modEventBus.addListener(this::commonSetup);

        GeckoLib.initialize();
        CapabilityEvents.register(modEventBus, MinecraftForge.EVENT_BUS);

        LOGGER.info("LSO Body Modification initialized");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> CreateIntegrationBridge.registerEngineeringEyeGoggles(player -> {
            if (player == null) {
                return false;
            }
            return BodyModificationProvider.get(player).map(cap -> {
                OrganMountState eye = cap.getOrganMount(InterfaceSlot.EYE);
                return eye.isActive()
                        && eye.getOrganStack().getItem() instanceof EngineeringEyeItem
                        && PowerAndCoreLogic.isOrganPowered(cap, InterfaceSlot.EYE);
            }).orElse(false);
        }));
        LOGGER.debug("LSO Body Modification commonSetup");
    }
}
