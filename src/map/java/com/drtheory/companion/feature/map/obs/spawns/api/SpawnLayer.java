package com.drtheory.companion.feature.map.obs.spawns.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.spawns.MapSpawnOverlay;
import com.drtheory.companion.feature.map.obs.spawns.SpawnObs;
import com.drtheory.companion.feature.map.obs.spawns.SpawnObserver;
import com.drtheory.companion.feature.map.obs.spawns.SpawnSources;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.List;

/** The entry point of the observed spawn areas and elites for the map: its layer (see {@link MapLayer}). */
public final class SpawnLayer {

    public static MapLayer layer() {
        return MapSpawnOverlay.INSTANCE;
    }

    /** The spawn areas' and elites' part of the observation lifecycle (see {@link ObsCategory}). */
    public static ObsCategory category() {
        return SpawnObs.INSTANCE;
    }

    /** The observed spawn areas of a world (a snapshot; empty when none were seen). */
    public static List<SpawnArea> areas(String world) {
        return SpawnObserver.areas(world);
    }

    /** The spawn area of a mob UUID in a world, or null when it was not seen in one. */
    public static SpawnArea areaOf(String world, String uuid) {
        return SpawnObserver.areaOf(world, uuid);
    }

    /** Changes whenever the spawn areas of a world do. */
    public static long version(String world) {
        return SpawnObserver.version(world);
    }

    /** The spawn areas of a world as level-range sources for the region ranges. */
    public static List<RegionRanges.Source> rangeSources(String world) {
        return SpawnSources.of(world);
    }

    /** Changes whenever {@link #rangeSources} does. */
    public static int rangeVersion(String world) {
        return SpawnSources.version(world);
    }

    private SpawnLayer() {}
}
