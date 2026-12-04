package com.lsobodymod.capability;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

/**
 * Forge capability provider for {@link IBodyModificationCapability}.
 */
public class BodyModificationProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation CAPABILITY_ID = new ResourceLocation(LSOBodyMod.MODID, "body_modification");
    public static final Capability<IBodyModificationCapability> BODY_MOD_CAPABILITY =
            CapabilityManager.get(new CapabilityToken<>() {});

    private final BodyModificationCapability backend = new BodyModificationCapability();
    private final LazyOptional<IBodyModificationCapability> optional = LazyOptional.of(() -> backend);

    public static LazyOptional<IBodyModificationCapability> get(Player player) {
        return player.getCapability(BODY_MOD_CAPABILITY);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return BODY_MOD_CAPABILITY.orEmpty(cap, optional);
    }

    @Override
    public CompoundTag serializeNBT() {
        return backend.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        backend.deserializeNBT(nbt);
    }

    public void invalidate() {
        optional.invalidate();
    }
}
