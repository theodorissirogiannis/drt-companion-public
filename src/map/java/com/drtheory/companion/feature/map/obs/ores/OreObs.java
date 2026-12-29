package com.drtheory.companion.feature.map.obs.ores;

import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import java.util.Map;

/** The ores' part of the map's observation lifecycle: the pack file (the ore tracker saves itself with the scan). */
public final class OreObs implements ObsCategory {

    public static final OreObs INSTANCE = new OreObs();

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("ores.json", OreStore.SCHEMA);
    }
}
