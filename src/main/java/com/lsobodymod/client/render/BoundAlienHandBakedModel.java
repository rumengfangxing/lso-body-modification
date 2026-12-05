package com.lsobodymod.client.render;

import com.lsobodymod.item.BoundAlienHandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.model.BakedModelWrapper;

import javax.annotation.Nullable;

/**
 * Dynamic 2D item model wrapper for {@link BoundAlienHandItem} proxies.
 * Resolves {@link BoundAlienHandItem#TAG_SOURCE_ITEM} to delegate the hotbar/inventory
 * icon directly to the equipped source prosthetic item's baked model.
 */
@OnlyIn(Dist.CLIENT)
public class BoundAlienHandBakedModel extends BakedModelWrapper<BakedModel> {
    private final ItemOverrides dynamicOverrides;

    public BoundAlienHandBakedModel(BakedModel originalModel) {
        super(originalModel);
        this.dynamicOverrides = new ItemOverrides() {
            @Nullable
            @Override
            public BakedModel resolve(BakedModel model,
                                      ItemStack stack,
                                      @Nullable ClientLevel level,
                                      @Nullable LivingEntity entity,
                                      int seed) {
                Item sourceItem = BoundAlienHandItem.resolveSourceItem(stack);
                if (sourceItem != null && !(sourceItem instanceof BoundAlienHandItem)) {
                    ItemStack sourceStack = new ItemStack(sourceItem);
                    BakedModel sourceModel = Minecraft.getInstance()
                            .getItemRenderer()
                            .getItemModelShaper()
                            .getItemModel(sourceStack);
                    if (sourceModel != null && sourceModel != model && sourceModel != BoundAlienHandBakedModel.this) {
                        BakedModel resolved = sourceModel.getOverrides().resolve(sourceModel, sourceStack, level, entity, seed);
                        return resolved != null ? resolved : sourceModel;
                    }
                }
                BakedModel fallback = BoundAlienHandBakedModel.this.originalModel
                        .getOverrides()
                        .resolve(BoundAlienHandBakedModel.this.originalModel, stack, level, entity, seed);
                return fallback != null ? fallback : BoundAlienHandBakedModel.this.originalModel;
            }
        };
    }

    @Override
    public ItemOverrides getOverrides() {
        return this.dynamicOverrides;
    }
}
