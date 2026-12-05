package com.lsobodymod.registry;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.item.BioOrganItem;
import com.lsobodymod.item.BoundAlienHandItem;
import com.lsobodymod.item.CraftedProstheticItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Creative mode tab registration for {@link LSOBodyMod}.
 */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LSOBodyMod.MODID);

    public static final RegistryObject<CreativeModeTab> LSOBODYMOD_TAB = CREATIVE_MODE_TABS.register(
            "lsobodymod_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("creativetab.lsobodymod.main"))
                    .icon(() -> new ItemStack(ModItems.NATIVE_ARM.get()))
                    .displayItems((parameters, output) -> {
                        for (RegistryObject<Item> entry : LSOBodyMod.ITEMS.getEntries()) {
                            if (entry.getId().getPath().startsWith("test_")) {
                                continue;
                            }
                            Item item = entry.get();
                            if (item instanceof BoundAlienHandItem) {
                                continue;
                            }
                            if (item instanceof CraftedProstheticItem) {
                                for (String matId : new String[]{
                                        "minecraft:wood",
                                        "create:andesite_alloy",
                                        "minecraft:iron",
                                        "create:brass"
                                }) {
                                    ItemStack variant = new ItemStack(item);
                                    CraftedProstheticItem.setMaterialId(variant, matId);
                                    output.accept(variant);
                                }
                            } else if (item instanceof BioOrganItem) {
                                ItemStack purified = new ItemStack(item);
                                BioOrganItem.setPurified(purified, true);
                                output.accept(purified);
                            } else {
                                output.accept(item);
                            }
                        }
                    })
                    .build()
    );

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
