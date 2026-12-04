package com.lsobodymod.mixin;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.client.screen.BodyHealthScreenAccess;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import sfiomn.legendarysurvivaloverhaul.client.screens.BodyHealthScreen;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Exposes LSO {@link BodyHealthScreen} healing fields via cached reflection so
 * {@code ClientScreenEvents} can preserve medical-item healing without hard {@code @Shadow} bindings.
 */
@Mixin(value = BodyHealthScreen.class, remap = false)
public abstract class BodyHealthScreenMixin implements BodyHealthScreenAccess {
    @Unique
    private static final Map<String, Field> lsobodymod$FIELD_CACHE = new ConcurrentHashMap<>();

    @Unique
    private static final Map<String, Boolean> lsobodymod$MISSING_FIELDS = new ConcurrentHashMap<>();

    @Unique
    @Nullable
    private static Field lsobodymod$getField(String name) {
        if (lsobodymod$MISSING_FIELDS.containsKey(name)) {
            return null;
        }
        Field cached = lsobodymod$FIELD_CACHE.get(name);
        if (cached != null) {
            return cached;
        }
        try {
            Field field = BodyHealthScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            lsobodymod$FIELD_CACHE.put(name, field);
            return field;
        } catch (ReflectiveOperationException e) {
            lsobodymod$MISSING_FIELDS.put(name, Boolean.TRUE);
            LSOBodyMod.LOGGER.warn("Unable to reflect BodyHealthScreen field '{}': {}", name, e.getMessage());
            return null;
        }
    }

    @Unique
    @Nullable
    private Object lsobodymod$readField(String name) {
        Field field = lsobodymod$getField(name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(this);
        } catch (IllegalAccessException e) {
            lsobodymod$MISSING_FIELDS.put(name, Boolean.TRUE);
            LSOBodyMod.LOGGER.warn("Unable to read BodyHealthScreen field '{}': {}", name, e.getMessage());
            return null;
        }
    }

    @Override
    public String lsobodymod$getItemRegistryName() {
        Object val = lsobodymod$readField("itemRegistryName");
        return val instanceof String s ? s : null;
    }

    @Override
    public InteractionHand lsobodymod$getHand() {
        Object val = lsobodymod$readField("hand");
        return val instanceof InteractionHand h ? h : null;
    }

    @Override
    public int lsobodymod$getHealingCharges() {
        Object val = lsobodymod$readField("healingCharges");
        return val instanceof Number n ? n.intValue() : 0;
    }

    @Override
    public float lsobodymod$getHealingValue() {
        Object val = lsobodymod$readField("healingValue");
        return val instanceof Number n ? n.floatValue() : 0.0f;
    }

    @Override
    public int lsobodymod$getHealingTime() {
        Object val = lsobodymod$readField("healingTime");
        return val instanceof Number n ? n.intValue() : 0;
    }

    @Override
    public boolean lsobodymod$isConsumeItem() {
        Object val = lsobodymod$readField("consumeItem");
        return val instanceof Boolean b && b;
    }

    @Override
    public boolean lsobodymod$isApplyEffect() {
        Object val = lsobodymod$readField("applyEffect");
        return val instanceof Boolean b && b;
    }
}
