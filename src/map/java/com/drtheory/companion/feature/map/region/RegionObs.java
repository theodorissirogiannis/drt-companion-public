package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import java.util.Map;

/** The regions' part of the map's observation lifecycle: the pack file of the painted regions. */
public final class RegionObs implements ObsCategory {

    public static final RegionObs INSTANCE = new RegionObs();

    @Override
    public Map<String, Schema> packFiles() {
        return Map.of("regions-painted.json", RegionPaintStore.SCHEMA);
    }
}
