package com.lsobodymod.compat.biomass;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Default {@link IBiomassBridge} backed by KubeJS {@code player.getPersistentData()} NBT keys.
 */
public class KubeJSPersistentDataBiomassBridge implements IBiomassBridge {
    public static final String KEY_FUNGIFIED = "fungified";
    public static final String KEY_BIOMASS = "fungified_biomass";
    public static final String KEY_EVOLUTION = "fungified_evolution";
    public static final String KEY_HIGHEST_STAGE = "highest_fungified_stage";

    private static final int[] STAGE_MAX_BIOMASS = {0, 10, 50, 200, 1000, 10000};

    @Override
    public boolean isFungified(Player player) {
        if (player == null) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        return data.getInt(KEY_FUNGIFIED) > 0;
    }

    @Override
    public int getBiomass(Player player) {
        if (player == null || !isFungified(player)) {
            return 0;
        }
        int max = getMaxBiomass(player);
        int raw = Math.max(0, player.getPersistentData().getInt(KEY_BIOMASS));
        return max > 0 ? Math.min(raw, max) : 0;
    }

    @Override
    public int getMaxBiomass(Player player) {
        if (player == null || !isFungified(player)) {
            return 0;
        }
        int stage = getEvolutionStage(player);
        if (stage <= 0) {
            return 0;
        }
        if (stage >= STAGE_MAX_BIOMASS.length) {
            return STAGE_MAX_BIOMASS[STAGE_MAX_BIOMASS.length - 1];
        }
        return STAGE_MAX_BIOMASS[stage];
    }

    @Override
    public boolean consumeBiomass(Player player, int amount) {
        if (player == null || amount < 0 || !isFungified(player)) {
            return false;
        }
        if (amount == 0) {
            return true;
        }
        int current = getBiomass(player);
        if (current < amount) {
            return false;
        }
        int next = Math.max(0, Math.min(getMaxBiomass(player), current - amount));
        player.getPersistentData().putInt(KEY_BIOMASS, next);
        return true;
    }

    @Override
    public void addBiomass(Player player, int amount) {
        if (player == null || amount <= 0 || !isFungified(player)) {
            return;
        }
        int max = getMaxBiomass(player);
        if (max <= 0) {
            return;
        }
        int current = getBiomass(player);
        long sum = (long) current + amount;
        int next = (int) Math.min(sum, (long) max);
        player.getPersistentData().putInt(KEY_BIOMASS, next);
    }

    @Override
    public int getEvolutionStage(Player player) {
        if (player == null) {
            return 0;
        }
        CompoundTag data = player.getPersistentData();
        int stage = data.getInt(KEY_EVOLUTION);
        if (stage <= 0 && data.getInt(KEY_FUNGIFIED) > 0) {
            stage = data.getInt(KEY_HIGHEST_STAGE);
        }
        return Math.max(0, stage);
    }
}
