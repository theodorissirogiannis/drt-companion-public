package com.drtheory.companion.feature.map.obs.chests.api;

/** Where chest key data comes from; the UI only asks this ({@link ChestKeys#active()}). A parsed list ({@link ChestKeys}) is one, observed data can be another. */
public interface ChestKeySource {

    /** Whether the source has any key data for the world (false hides the "Key:" line, the KEY DROP sliders and the filter). */
    boolean hasData(String world);

    /** The key data of the chest block at that position, or null. */
    ChestKeys.Key find(String world, int x, int y, int z);
}
