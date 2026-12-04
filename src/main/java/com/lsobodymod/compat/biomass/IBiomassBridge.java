package com.lsobodymod.compat.biomass;

import net.minecraft.world.entity.player.Player;

/**
 * Abstraction for querying and mutating a player's fungal biomass state.
 * Decouples mod logic from the underlying storage/CoreMod implementation.
 */
public interface IBiomassBridge {

    boolean isFungified(Player player);

    int getBiomass(Player player);

    int getMaxBiomass(Player player);

    /**
     * Attempts to consume {@code amount} biomass from the player.
     *
     * @return true if the player had enough biomass and it was consumed
     */
    boolean consumeBiomass(Player player, int amount);

    /**
     * Adds {@code amount} biomass to the player, clamped to {@link #getMaxBiomass(Player)}.
     */
    void addBiomass(Player player, int amount);

    int getEvolutionStage(Player player);
}
