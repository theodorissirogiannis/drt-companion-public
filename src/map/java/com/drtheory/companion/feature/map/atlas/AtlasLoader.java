package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.io.BundledJson;

/**
 * Reads the region data that ships in the jar ({@code /assets/drtcompanion/map/subregions.json}). Nothing is read from the game folder:
 * the data is part of the mod, so a player has it without any download. A missing or unreadable resource means "not available" (null),
 * never an exception. Pure.
 */
public final class AtlasLoader {

    public static final String RESOURCE = "/assets/drtcompanion/map/subregions.json";

    /** The bundled data, or null when it cannot be read. */
    public static AtlasData load() {
        return BundledJson.read(RESOURCE, AtlasParser::parse, null);
    }

    private AtlasLoader() {}
}
