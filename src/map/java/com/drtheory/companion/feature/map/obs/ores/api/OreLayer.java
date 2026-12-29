package com.drtheory.companion.feature.map.obs.ores.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.ores.MapOreOverlay;
import com.drtheory.companion.feature.map.obs.ores.OreObs;
import com.drtheory.companion.feature.map.obs.ores.OreTracker;
import java.util.List;

/** The entry point of the ores for the map: its layer (see {@link MapLayer}). */
public final class OreLayer {

    public static MapLayer layer() {
        return MapOreOverlay.INSTANCE;
    }

    /** The ores' part of the observation lifecycle (see {@link ObsCategory}). */
    public static ObsCategory category() {
        return OreObs.INSTANCE;
    }

    /** Whether chunk scans should look for ore now. */
    public static boolean recording() {
        return OreTracker.recording();
    }

    /** The exposed ore blocks one chunk scan found, to merge into the veins of a world. */
    public static void record(String world, int cx, int cz, List<OreExposure.OreBlock> found) {
        OreTracker.record(world, cx, cz, found);
    }

    /** An ore block the player mined: its vein counts as mined. */
    public static void oreMined(String world, String type, int x, int y, int z) {
        OreTracker.oreMined(world, type, x, y, z);
    }

    /** One tick of the ore recording. */
    public static void tick(long now) {
        OreTracker.tick(now);
    }

    /** Writes the ore veins of every world that changed. */
    public static void saveAll() {
        OreTracker.saveAll();
    }

    /** The ore veins of a world (a snapshot). */
    public static List<OreVein> veins(String world) {
        return OreTracker.veins(world);
    }

    /** Changes whenever the veins of a world do. */
    public static long version(String world) {
        return OreTracker.version(world);
    }

    private OreLayer() {}
}
