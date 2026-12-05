package com.lsobodymod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lsobodymod.LSOBodyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Client-side JSON reload listener loading default anatomical bone mount transforms
 * ({@code head}, {@code body}, {@code leftArm}, {@code rightArm}, {@code leftLeg}, {@code rightLeg})
 * and per-item override transforms from {@code assets/<namespace>/mounts/*.json}.
 */
@Mod.EventBusSubscriber(modid = LSOBodyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class MountTransformManager extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DIRECTORY = "mounts";

    private static final Map<String, MountTransform> BUILTIN_SLOT_DEFAULTS = Map.of(
            "head", new MountTransform(0.0f, -0.25f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false),
            "body", new MountTransform(0.0f, 0.375f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false),
            "leftArm", new MountTransform(0.0625f, 0.125f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false),
            "rightArm", new MountTransform(-0.0625f, 0.125f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false),
            "leftLeg", new MountTransform(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false),
            "rightLeg", new MountTransform(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, false)
    );

    public static final MountTransformManager INSTANCE = new MountTransformManager();

    private volatile Map<String, MountTransform> slotDefaults = new HashMap<>(BUILTIN_SLOT_DEFAULTS);
    private volatile Map<ResourceLocation, MountTransform> itemOverrides = Collections.emptyMap();
    private volatile Map<ResourceLocation, Map<String, MountTransform>> itemSlotOverrides = Collections.emptyMap();
    private volatile Map<ResourceLocation, ItemVisualSpec> itemVisualSpecs = Collections.emptyMap();

    private MountTransformManager() {
        super(GSON, DIRECTORY);
    }

    @SubscribeEvent
    public static void onRegisterClientReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(INSTANCE);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<String, MountTransform> loadedSlots = new HashMap<>(BUILTIN_SLOT_DEFAULTS);
        Map<ResourceLocation, MountTransform> loadedItems = new HashMap<>();
        Map<ResourceLocation, Map<String, MountTransform>> loadedItemSlots = new HashMap<>();
        Map<ResourceLocation, ItemVisualSpec> loadedVisualSpecs = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            try {
                if (!entry.getValue().isJsonObject()) {
                    LSOBodyMod.LOGGER.warn("Mount file {} root is not a JSON object, skipping", fileId);
                    continue;
                }
                JsonObject root = entry.getValue().getAsJsonObject();

                if (root.has("slots")) {
                    if (root.get("slots").isJsonObject()) {
                        JsonObject slotsObj = root.getAsJsonObject("slots");
                        for (Map.Entry<String, JsonElement> slotEntry : slotsObj.entrySet()) {
                            if (slotEntry.getValue().isJsonObject()) {
                                loadedSlots.put(slotEntry.getKey(),
                                        parseTransform(slotEntry.getValue().getAsJsonObject(), MountTransform.IDENTITY, fileId));
                            } else {
                                LSOBodyMod.LOGGER.warn("Slot '{}' in mount file {} is not an object",
                                        slotEntry.getKey(), fileId);
                            }
                        }
                    } else {
                        LSOBodyMod.LOGGER.warn("'slots' in mount file {} is not an object", fileId);
                    }
                }

                if (root.has("items")) {
                    if (root.get("items").isJsonObject()) {
                        JsonObject itemsObj = root.getAsJsonObject("items");
                        for (Map.Entry<String, JsonElement> itemEntry : itemsObj.entrySet()) {
                            if (!itemEntry.getValue().isJsonObject()) {
                                LSOBodyMod.LOGGER.warn("Item entry '{}' in mount file {} is not an object",
                                        itemEntry.getKey(), fileId);
                                continue;
                            }
                            ResourceLocation itemId = ResourceLocation.tryParse(itemEntry.getKey());
                            if (itemId != null) {
                                JsonObject itemObj = itemEntry.getValue().getAsJsonObject();
                                MountTransform itemTransform = parseTransform(itemObj, MountTransform.IDENTITY, fileId);
                                loadedItems.put(itemId, itemTransform);
                                parseSlotOverrides(itemObj, itemId, itemTransform, loadedItemSlots, fileId);
                                ItemVisualSpec visualSpec = parseVisualSpec(itemObj, fileId);
                                if (visualSpec != null) {
                                    loadedVisualSpecs.put(itemId, visualSpec);
                                }
                            } else {
                                LSOBodyMod.LOGGER.warn("Invalid item id '{}' in mount file {}",
                                        itemEntry.getKey(), fileId);
                            }
                        }
                    } else {
                        LSOBodyMod.LOGGER.warn("'items' in mount file {} is not an object", fileId);
                    }
                }

                if (root.has("item")) {
                    JsonElement itemEl = root.get("item");
                    if (itemEl.isJsonPrimitive() && itemEl.getAsJsonPrimitive().isString()) {
                        ResourceLocation itemId = ResourceLocation.tryParse(itemEl.getAsString());
                        if (itemId != null) {
                            MountTransform itemTransform = parseTransform(root, MountTransform.IDENTITY, fileId);
                            loadedItems.put(itemId, itemTransform);
                            parseSlotOverrides(root, itemId, itemTransform, loadedItemSlots, fileId);
                            ItemVisualSpec visualSpec = parseVisualSpec(root, fileId);
                            if (visualSpec != null) {
                                loadedVisualSpecs.put(itemId, visualSpec);
                            }
                        } else {
                            LSOBodyMod.LOGGER.warn("Invalid item id '{}' in mount file {}",
                                    itemEl.getAsString(), fileId);
                        }
                    } else {
                        LSOBodyMod.LOGGER.warn("'item' in mount file {} is not a string", fileId);
                    }
                }
            } catch (Exception e) {
                LSOBodyMod.LOGGER.error("Failed to parse mount file {}, skipping", fileId, e);
            }
        }

        this.slotDefaults = Collections.unmodifiableMap(loadedSlots);
        this.itemOverrides = Collections.unmodifiableMap(loadedItems);
        Map<ResourceLocation, Map<String, MountTransform>> frozenSlotOverrides = new HashMap<>();
        for (Map.Entry<ResourceLocation, Map<String, MountTransform>> e : loadedItemSlots.entrySet()) {
            frozenSlotOverrides.put(e.getKey(), Collections.unmodifiableMap(e.getValue()));
        }
        this.itemSlotOverrides = Collections.unmodifiableMap(frozenSlotOverrides);
        this.itemVisualSpecs = Collections.unmodifiableMap(loadedVisualSpecs);
        LSOBodyMod.LOGGER.debug("Loaded {} slot mount defaults, {} item overrides, {} per-slot item overrides, and {} visual specs",
                loadedSlots.size(), loadedItems.size(), frozenSlotOverrides.size(), loadedVisualSpecs.size());
    }

    private static void parseSlotOverrides(JsonObject itemObj,
                                           ResourceLocation itemId,
                                           MountTransform itemFallback,
                                           Map<ResourceLocation, Map<String, MountTransform>> target,
                                           ResourceLocation fileId) {
        if (!itemObj.has("overrides")) {
            return;
        }
        if (!itemObj.get("overrides").isJsonObject()) {
            LSOBodyMod.LOGGER.warn("'overrides' for item '{}' in mount file {} is not an object", itemId, fileId);
            return;
        }
        JsonObject overridesObj = itemObj.getAsJsonObject("overrides");
        Map<String, MountTransform> slotMap = target.computeIfAbsent(itemId, k -> new HashMap<>());
        for (Map.Entry<String, JsonElement> entry : overridesObj.entrySet()) {
            if (entry.getValue().isJsonObject()) {
                slotMap.put(entry.getKey(),
                        parseTransform(entry.getValue().getAsJsonObject(), itemFallback, fileId));
            } else {
                LSOBodyMod.LOGGER.warn("Slot override '{}' for item '{}' in mount file {} is not an object",
                        entry.getKey(), itemId, fileId);
            }
        }
    }

    public MountTransform getSlotDefault(String boneName) {
        if (boneName == null) {
            return MountTransform.IDENTITY;
        }
        return slotDefaults.getOrDefault(boneName, MountTransform.IDENTITY);
    }

    public MountTransform getItemOverride(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return itemId != null ? itemOverrides.get(itemId) : null;
    }

    public MountTransform getItemSlotOverride(String boneName, String slotName, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        Map<String, MountTransform> slotMap = itemSlotOverrides.get(itemId);
        if (slotMap == null || slotMap.isEmpty()) {
            return null;
        }
        if (slotName != null && slotMap.containsKey(slotName)) {
            return slotMap.get(slotName);
        }
        return boneName != null ? slotMap.get(boneName) : null;
    }

    public MountTransform getEffectiveTransform(String boneName, ItemStack stack) {
        return getEffectiveTransform(boneName, null, stack);
    }

    public MountTransform getEffectiveTransform(String boneName, String slotName, ItemStack stack) {
        MountTransform base = getSlotDefault(boneName);
        MountTransform resolvedOverride = resolveItemOrSlotOverride(boneName, slotName, stack);
        return resolvedOverride != null ? base.combine(resolvedOverride) : base;
    }

    public void applySlotDefault(PoseStack poseStack, String boneName) {
        getSlotDefault(boneName).apply(poseStack);
    }

    public void applyItemOverride(PoseStack poseStack, String boneName, String slotName, ItemStack stack) {
        MountTransform resolvedOverride = resolveItemOrSlotOverride(boneName, slotName, stack);
        if (resolvedOverride != null) {
            resolvedOverride.apply(poseStack);
        }
    }

    public void applyItemOverrideWithoutMirror(PoseStack poseStack, String boneName, String slotName, ItemStack stack) {
        MountTransform resolvedOverride = resolveItemOrSlotOverride(boneName, slotName, stack);
        if (resolvedOverride != null) {
            resolvedOverride.applyWithoutMirror(poseStack);
        }
    }

    public boolean isItemMirroredOnly(String boneName, String slotName, ItemStack stack) {
        MountTransform resolvedOverride = resolveItemOrSlotOverride(boneName, slotName, stack);
        return resolvedOverride != null && resolvedOverride.mirror();
    }

    public ResourceLocation resolveModelId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        ItemVisualSpec spec = itemVisualSpecs.get(itemId);
        return (spec != null && spec.modelId() != null) ? spec.modelId() : itemId;
    }

    public ResourceLocation resolveAnimationId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        ItemVisualSpec spec = itemVisualSpecs.get(itemId);
        if (spec != null && spec.animationId() != null) {
            return spec.animationId();
        }
        return (spec != null && spec.modelId() != null) ? spec.modelId() : itemId;
    }

    public ResourceLocation resolveTextureId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        ItemVisualSpec spec = itemVisualSpecs.get(itemId);
        if (spec != null && spec.textureId() != null) {
            return spec.textureId();
        }
        return (spec != null && spec.modelId() != null) ? spec.modelId() : itemId;
    }

    public float[] resolveConfiguredTint(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        ItemVisualSpec spec = itemVisualSpecs.get(itemId);
        if (spec == null || spec.tint() == null) {
            return null;
        }
        float[] t = spec.tint();
        return new float[]{t[0], t[1], t[2]};
    }

    public boolean isMirrored(String boneName, String slotName, ItemStack stack) {
        boolean mirrored = getSlotDefault(boneName).mirror();
        MountTransform resolvedOverride = resolveItemOrSlotOverride(boneName, slotName, stack);
        if (resolvedOverride != null) {
            mirrored ^= resolvedOverride.mirror();
        }
        return mirrored;
    }

    private MountTransform resolveItemOrSlotOverride(String boneName, String slotName, ItemStack stack) {
        MountTransform slotOverride = getItemSlotOverride(boneName, slotName, stack);
        if (slotOverride != null) {
            return slotOverride;
        }
        return getItemOverride(stack);
    }

    private static ItemVisualSpec parseVisualSpec(JsonObject obj, ResourceLocation fileId) {
        ResourceLocation modelId = readResourceLocation(obj, "model", fileId);
        ResourceLocation animationId = readResourceLocation(obj, "animation", fileId);
        ResourceLocation textureId = readResourceLocation(obj, "texture", fileId);
        float[] tint = obj.has("tint") ? readVec3(obj, "tint", 1.0f, 1.0f, 1.0f, fileId) : null;
        if (modelId == null && animationId == null && textureId == null && tint == null) {
            return null;
        }
        return new ItemVisualSpec(modelId, animationId, textureId, tint);
    }

    private static ResourceLocation readResourceLocation(JsonObject obj, String key, ResourceLocation fileId) {
        if (!obj.has(key)) {
            return null;
        }
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            ResourceLocation loc = ResourceLocation.tryParse(el.getAsString());
            if (loc != null) {
                return loc;
            }
        }
        LSOBodyMod.LOGGER.warn("Field '{}' in mount file {} is not a valid ResourceLocation", key, fileId);
        return null;
    }

    private static MountTransform parseTransform(JsonObject obj, MountTransform fallback, ResourceLocation fileId) {
        MountTransform fb = fallback != null ? fallback : MountTransform.IDENTITY;
        float[] offset = readVec3(obj, "offset", fb.offsetX(), fb.offsetY(), fb.offsetZ(), fileId);
        float[] rotation = readVec3(obj, "rotation", fb.rotationX(), fb.rotationY(), fb.rotationZ(), fileId);
        float[] scale = readVec3(obj, "scale", fb.scaleX(), fb.scaleY(), fb.scaleZ(), fileId);
        boolean mirror = readBoolean(obj, "mirror", fb.mirror(), fileId);
        return new MountTransform(
                offset[0], offset[1], offset[2],
                rotation[0], rotation[1], rotation[2],
                scale[0], scale[1], scale[2],
                mirror
        );
    }

    private static float[] readVec3(JsonObject obj, String key, float defX, float defY, float defZ,
                                    ResourceLocation fileId) {
        if (!obj.has(key)) {
            return new float[]{defX, defY, defZ};
        }
        JsonElement el = obj.get(key);
        if (!el.isJsonArray()) {
            LSOBodyMod.LOGGER.warn("Field '{}' in mount file {} is not a JSON array, using default", key, fileId);
            return new float[]{defX, defY, defZ};
        }
        JsonArray arr = el.getAsJsonArray();
        float x = arr.size() > 0 ? readFloat(arr.get(0), defX, key + "[0]", fileId) : defX;
        float y = arr.size() > 1 ? readFloat(arr.get(1), defY, key + "[1]", fileId) : defY;
        float z = arr.size() > 2 ? readFloat(arr.get(2), defZ, key + "[2]", fileId) : defZ;
        return new float[]{x, y, z};
    }

    private static float readFloat(JsonElement el, float def, String fieldName, ResourceLocation fileId) {
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            try {
                float v = el.getAsFloat();
                if (Float.isFinite(v)) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        LSOBodyMod.LOGGER.warn("Field '{}' in mount file {} is not a finite number, using default {}",
                fieldName, fileId, def);
        return def;
    }

    private static boolean readBoolean(JsonObject obj, String key, boolean def, ResourceLocation fileId) {
        if (!obj.has(key)) {
            return def;
        }
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean()) {
            return el.getAsBoolean();
        }
        LSOBodyMod.LOGGER.warn("Field '{}' in mount file {} is not a boolean, using default {}", key, fileId, def);
        return def;
    }

    public record ItemVisualSpec(
            ResourceLocation modelId,
            ResourceLocation animationId,
            ResourceLocation textureId,
            float[] tint
    ) {
    }

    /**
     * Immutable 3D transform applied to a player anatomical bone before rendering a prosthetic or organ.
     */
    public record MountTransform(
            float offsetX, float offsetY, float offsetZ,
            float rotationX, float rotationY, float rotationZ,
            float scaleX, float scaleY, float scaleZ,
            boolean mirror
    ) {
        public static final MountTransform IDENTITY = new MountTransform(
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, 1.0f,
                false
        );

        public MountTransform combine(MountTransform override) {
            if (override == null) {
                return this;
            }
            return new MountTransform(
                    this.offsetX + override.offsetX,
                    this.offsetY + override.offsetY,
                    this.offsetZ + override.offsetZ,
                    this.rotationX + override.rotationX,
                    this.rotationY + override.rotationY,
                    this.rotationZ + override.rotationZ,
                    this.scaleX * override.scaleX,
                    this.scaleY * override.scaleY,
                    this.scaleZ * override.scaleZ,
                    this.mirror ^ override.mirror
            );
        }

        public void apply(PoseStack poseStack) {
            if (offsetX != 0.0f || offsetY != 0.0f || offsetZ != 0.0f) {
                poseStack.translate(offsetX, offsetY, offsetZ);
            }
            if (rotationZ != 0.0f) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(rotationZ));
            }
            if (rotationY != 0.0f) {
                poseStack.mulPose(Axis.YP.rotationDegrees(rotationY));
            }
            if (rotationX != 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(rotationX));
            }
            float sx = mirror ? -scaleX : scaleX;
            if (sx != 1.0f || scaleY != 1.0f || scaleZ != 1.0f) {
                poseStack.scale(sx, scaleY, scaleZ);
            }
        }

        public void applyWithoutMirror(PoseStack poseStack) {
            if (offsetX != 0.0f || offsetY != 0.0f || offsetZ != 0.0f) {
                poseStack.translate(offsetX, offsetY, offsetZ);
            }
            if (rotationZ != 0.0f) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(rotationZ));
            }
            if (rotationY != 0.0f) {
                poseStack.mulPose(Axis.YP.rotationDegrees(rotationY));
            }
            if (rotationX != 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(rotationX));
            }
            if (scaleX != 1.0f || scaleY != 1.0f || scaleZ != 1.0f) {
                poseStack.scale(scaleX, scaleY, scaleZ);
            }
        }
    }
}
