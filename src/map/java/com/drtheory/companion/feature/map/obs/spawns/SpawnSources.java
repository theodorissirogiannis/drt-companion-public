package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The observed spawn areas of a world as {@link RegionRanges.Source}s: centre and tier ranges from {@link SpawnLevels}. */
public final class SpawnSources {

    public static List<RegionRanges.Source> of(String world) {
        List<RegionRanges.Source> out = new ArrayList<>();
        SpawnLevels levels = SpawnLevels.bundled();
        for (SpawnArea a : new ArrayList<>(SpawnObserver.areas(world))) {
            List<SpawnLevels.Tiered> r = levels.ofArea(world, a);
            if (!r.isEmpty()) out.add(new RegionRanges.Source((a.minX() + a.maxX()) / 2, (a.minZ() + a.maxZ()) / 2, r));
        }
        return out;
    }

    /** Changes when areas are added (a cache key; the areas only grow). */
    public static synchronized int version(String world) {
        long now = System.currentTimeMillis();
        long[] c = CACHE.get(world); // {at, version}: counted at most every 2 s (callers ask every frame)
        if (c != null && now - c[0] < 2000L) return (int) c[1];
        int n = 0;
        for (SpawnArea a : SpawnObserver.areas(world)) n += 1 + a.levels().size();
        CACHE.put(world, new long[] {now, n});
        return n;
    }

    private static final Map<String, long[]> CACHE = new HashMap<>();

    private SpawnSources() {}
}
