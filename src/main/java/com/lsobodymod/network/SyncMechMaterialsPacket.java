package com.lsobodymod.network;

import com.lsobodymod.data.CraftedProstheticMaterialManager;
import com.lsobodymod.data.CraftedProstheticMaterialManager.MaterialScaling;
import com.lsobodymod.data.CraftedProstheticMaterialManager.MaterialSpec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * S2C packet synchronizing loaded {@link CraftedProstheticMaterialManager} definitions to clients.
 */
public class SyncMechMaterialsPacket {
    private final Map<String, MaterialSpec> materials;

    public SyncMechMaterialsPacket(Map<String, MaterialSpec> materials) {
        this.materials = materials != null ? new LinkedHashMap<>(materials) : Map.of();
    }

    public SyncMechMaterialsPacket(FriendlyByteBuf buf) {
        int rawCount = buf.readVarInt();
        int count = Math.max(0, Math.min(1024, rawCount));
        if (rawCount < 0 || rawCount > 1024) {
            throw new IllegalArgumentException("Invalid mech materials count: " + rawCount);
        }
        Map<String, MaterialSpec> read = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            String materialId = buf.readUtf();
            int tier = buf.readVarInt();
            int tintColor = buf.readInt();
            String finishPreset = buf.readUtf();
            MaterialScaling scaling = new MaterialScaling(
                    CraftedProstheticMaterialManager.sanitizeNonNegative(buf.readFloat(), 100.0f, 100000.0f),
                    CraftedProstheticMaterialManager.sanitizeNonNegative(buf.readFloat(), 0.25f, 100.0f),
                    CraftedProstheticMaterialManager.sanitizeNonNegative(buf.readFloat(), 0.25f, 100.0f),
                    CraftedProstheticMaterialManager.sanitizeNonNegative(buf.readFloat(), 1.0f, 100.0f),
                    CraftedProstheticMaterialManager.sanitizeNonNegative(buf.readFloat(), 0.5f, 100.0f),
                    CraftedProstheticMaterialManager.sanitizeFinite(buf.readFloat(), 0.0f, -10.0f, 100.0f)
            );
            read.put(materialId, new MaterialSpec(materialId, tier, tintColor, finishPreset, scaling));
        }
        this.materials = read;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(materials.size());
        for (MaterialSpec spec : materials.values()) {
            buf.writeUtf(spec.materialId());
            buf.writeVarInt(spec.tier());
            buf.writeInt(spec.tintColor());
            buf.writeUtf(spec.finishPreset());
            MaterialScaling s = spec.scaling();
            buf.writeFloat(s.baseDurability());
            buf.writeFloat(s.kMod());
            buf.writeFloat(s.kHp());
            buf.writeFloat(s.baseArmor());
            buf.writeFloat(s.armorPerCoreEff());
            buf.writeFloat(s.attackSpeedBonus());
        }
    }

    public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                CraftedProstheticMaterialManager.applyClientMaterials(materials));
        ctx.setPacketHandled(true);
    }
}
