package com.drtheory.companion.feature.map.obs.ponds.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.ponds.MapPondOverlay;
import com.drtheory.companion.feature.map.obs.ponds.PondObs;
import com.drtheory.companion.feature.map.obs.ponds.PondObserver;
import java.util.List;

/** The entry point of the ponds for the map: its layer (see {@link MapLayer}). */
public final class PondLayer {

    public static MapLayer layer() {
        return MapPondOverlay.INSTANCE;
    }

    /** The ponds' part of the observation lifecycle (see {@link ObsCategory}). */
    public static ObsCategory category() {
        return PondObs.INSTANCE;
    }

    /** The fish ponds of a map world: the live set for the active one, else what the file holds. */
    public static List<Pond> ponds(String world) {
        return PondObserver.ponds(world);
    }

    /** Changes whenever the ponds of a world do. */
    public static long version(String world) {
        return PondObserver.version(world);
    }

    private PondLayer() {}
}
