package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.feature.map.region.api.RegionLayer;
import java.io.File;

/**
 * Everything the observers learn lives in {@code map/observations/<world>/}; a capture copies that folder when it is
 * finished, so {@link #saveAll} makes the files current first (the observers otherwise rewrite them every 10 s).
 */
public final class Observations {

    /** Writes spawns.json, elites.json, ponds.json, chests.json and npcs.json when changed and flushes the jsonl logs of the world. */
    public static void saveAll(String world) {
        for (ObsCategory c : ObsCategoryList.saving()) c.saveNow(world);
        RegionLayer.flushLog();
    }

    /** {@code <base>/map/observations/<world>/<name>}: where every observer keeps its file for a map world (andalucia, avalon-city ...). */
    public static File file(File base, String world, String name) {
        return new File(base, "map/observations/" + world + "/" + name);
    }

    private Observations() {}
}
