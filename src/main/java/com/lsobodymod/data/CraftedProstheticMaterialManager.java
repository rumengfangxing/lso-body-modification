package com.lsobodymod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.network.ModNetwork;
import com.lsobodymod.network.SyncMechMaterialsPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-side data-driven reload listener loading {@code data/lsobodymod/mech_materials/*.json}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CraftedProstheticMaterialManager extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DIRECTORY = "mech_materials";

    public static final CraftedProstheticMaterialManager INSTANCE = new CraftedProstheticMaterialManager();

    public record MaterialScaling(
            float baseDurability,
            float kMod,
            float kHp,
            float baseArmor,
            float armorPerCoreEff,
            float attackSpeedBonus
    ) {
        public static final MaterialScaling DEFAULT = new MaterialScaling(100.0f, 0.25f, 0.25f, 1.0f, 0.5f, 0.0f);
    }

    public record MaterialSpec(
            String materialId,
            int tier,
            int tintColor,
            String finishPreset,
            MaterialScaling scaling
    ) {
        public float baseDurability() {
            return scaling.baseDurability();
        }

        public float kMod() {
            return scaling.kMod();
        }

        public float kHp() {
            return scaling.kHp();
        }

        public float baseArmor() {
            return scaling.baseArmor();
        }

        public float armorPerCoreEff() {
            return scaling.armorPerCoreEff();
        }

        public float attackSpeedBonus() {
            return scaling.attackSpeedBonus();
        }
    }

    private volatile Map<String, MaterialSpec> materials = Collections.emptyMap();

    public CraftedProstheticMaterialManager() {
        super(GSON, DIRECTORY);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        SyncMechMaterialsPacket packet = new SyncMechMaterialsPacket(INSTANCE.materials);
        if (event.getPlayer() != null) {
            ModNetwork.sendToPlayer(event.getPlayer(), packet);
        } else if (event.getPlayerList() != null) {
            for (ServerPlayer player : event.getPlayerList().getPlayers()) {
                ModNetwork.sendToPlayer(player, packet);
            }
        }
    }

    public static void applyClientMaterials(Map<String, MaterialSpec> synced) {
        INSTANCE.materials = synced != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(synced))
                : Collections.emptyMap();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<String, MaterialSpec> loaded = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject root = entry.getValue().getAsJsonObject();
                String materialId = GsonHelper.getAsString(root, "material_id", id.toString());
                int tier = GsonHelper.getAsInt(root, "tier", 1);
                String colorHex = GsonHelper.getAsString(root, "tint_color", "#FFFFFF");
                int tintColor = parseHexColor(colorHex);
                String finishPreset = GsonHelper.getAsString(root, "finish_preset", "matte");

                MaterialScaling scaling = MaterialScaling.DEFAULT;
                if (root.has("scaling") && root.get("scaling").isJsonObject()) {
                    JsonObject s = root.getAsJsonObject("scaling");
                    scaling = new MaterialScaling(
                            sanitizeNonNegative(GsonHelper.getAsFloat(s, "base_durability", 100.0f), 100.0f, 100000.0f),
                            sanitizeNonNegative(GsonHelper.getAsFloat(s, "k_mod", 0.25f), 0.25f, 100.0f),
                            sanitizeNonNegative(GsonHelper.getAsFloat(s, "k_hp", 0.25f), 0.25f, 100.0f),
                            sanitizeNonNegative(GsonHelper.getAsFloat(s, "base_armor", 1.0f), 1.0f, 100.0f),
                            sanitizeNonNegative(GsonHelper.getAsFloat(s, "armor_per_core_eff", 0.5f), 0.5f, 100.0f),
                            sanitizeFinite(GsonHelper.getAsFloat(s, "attack_speed_bonus", 0.0f), 0.0f, -10.0f, 100.0f)
                    );
                }

                loaded.put(materialId, new MaterialSpec(materialId, tier, tintColor, finishPreset, scaling));
            } catch (Exception e) {
                LSOBodyMod.LOGGER.warn("Failed to parse mech material {}: {}", id, e.getMessage());
            }
        }
        this.materials = Collections.unmodifiableMap(loaded);
        LSOBodyMod.LOGGER.info("Loaded {} crafted prosthetic materials", this.materials.size());
    }

    public MaterialSpec getMaterial(String materialId) {
        return materialId != null ? materials.get(materialId) : null;
    }

    public static MaterialSpec get(String materialId) {
        return INSTANCE.getMaterial(materialId);
    }

    public Map<String, MaterialSpec> getAllMaterials() {
        return materials;
    }

    public static float sanitizeNonNegative(float value, float fallback, float max) {
        return sanitizeFinite(value, fallback, 0.0f, max);
    }

    public static float sanitizeFinite(float value, float fallback, float min, float max) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    public static int parseHexColor(String hex) {
        if (hex == null || hex.isEmpty()) {
            return 0xFFFFFF;
        }
        String clean = hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        } else if (clean.startsWith("0x") || clean.startsWith("0X")) {
            clean = clean.substring(2);
        }
        try {
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return 0xFFFFFF;
        }
    }
}
