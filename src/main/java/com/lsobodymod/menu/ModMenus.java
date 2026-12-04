package com.lsobodymod.menu;

import com.lsobodymod.LSOBodyMod;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for {@link MenuType}s in {@link LSOBodyMod}.
 */
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, LSOBodyMod.MODID);

    public static final RegistryObject<MenuType<PlayerLimbsMenu>> PLAYER_LIMBS_MENU =
            MENUS.register("player_limbs", () -> IForgeMenuType.create(PlayerLimbsMenu::new));

    private ModMenus() {
    }

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
