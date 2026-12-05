package com.lsobodymod.loot;

import com.lsobodymod.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

import javax.annotation.Nonnull;

/**
 * Forge Global Loot Modifier injecting thematic body-modification interfaces, serums,
 * unpurified rare bio organs, and advanced/endgame modules into vanilla structure chests.
 */
public class BodyModChestLootModifier extends LootModifier {
    public static final Codec<BodyModChestLootModifier> CODEC = RecordCodecBuilder.create(
            inst -> codecStart(inst).apply(inst, BodyModChestLootModifier::new)
    );

    public BodyModChestLootModifier(LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected @Nonnull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ResourceLocation tableId = context.getQueriedLootTableId();
        if (tableId == null || !"minecraft".equals(tableId.getNamespace())) {
            return generatedLoot;
        }
        String path = tableId.getPath();
        if (!path.startsWith("chests/")) {
            return generatedLoot;
        }

        RandomSource rand = context.getRandom();
        switch (path) {
            case "chests/abandoned_mineshaft", "chests/stronghold_corridor" -> {
                if (rand.nextFloat() < 0.22f) {
                    int roll = rand.nextInt(3);
                    if (roll == 0) {
                        generatedLoot.add(new ItemStack(ModItems.SILK_TENDON_INTERFACE.get()));
                    } else if (roll == 1) {
                        generatedLoot.add(new ItemStack(ModItems.BIONIC_INTERFACE_NODE.get()));
                    } else {
                        generatedLoot.add(new ItemStack(ModItems.BIO_STABILIZER_SERUM.get(), 1 + rand.nextInt(2)));
                    }
                }
            }
            case "chests/ancient_city", "chests/woodland_mansion" -> {
                if (rand.nextFloat() < 0.30f) {
                    Item[] rareBioOrgans = {
                            ModItems.INFECTION_CORE.get(),
                            ModItems.ABYSSAL_MAW.get(),
                            ModItems.MARTYRS_PROOF.get(),
                            ModItems.FUNGAL_SAC.get()
                    };
                    generatedLoot.add(new ItemStack(rareBioOrgans[rand.nextInt(rareBioOrgans.length)]));
                    generatedLoot.add(new ItemStack(ModItems.BIO_STABILIZER_SERUM.get()));
                }
            }
            case "chests/nether_bridge", "chests/bastion_treasure" -> {
                if (rand.nextFloat() < 0.25f) {
                    Item[] midTierLoot = {
                            ModItems.MECH_INTERFACE_SOCKET.get(),
                            ModItems.SHEAR_BUFFER_PIN.get(),
                            ModItems.SLAG_SPITTER_SAC.get(),
                            ModItems.CALCIFIED_CORE.get()
                    };
                    generatedLoot.add(new ItemStack(midTierLoot[rand.nextInt(midTierLoot.length)]));
                }
            }
            case "chests/end_city_treasure" -> {
                if (rand.nextFloat() < 0.25f) {
                    Item[] endgameLoot = {
                            ModItems.SOUL_OVERLOAD_CAPACITOR.get(),
                            ModItems.TACTICAL_SCANNER_VISOR.get(),
                            ModItems.BIOMASS_CANNON.get()
                    };
                    generatedLoot.add(new ItemStack(endgameLoot[rand.nextInt(endgameLoot.length)]));
                }
            }
            default -> {
            }
        }
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
