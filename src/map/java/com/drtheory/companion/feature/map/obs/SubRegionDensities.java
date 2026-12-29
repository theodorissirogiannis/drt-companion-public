package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.DensityBands;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * The player's own mob-level samples, per sub-region: each spawn area's level counts go to the smallest sub-region outline that holds the
 * area's centre ({@link AtlasData#subRegionAt}); the densities are the distinct (tier, band) pairs of those levels
 * ({@link DensityBands}). The wiki shows them for a sub-region when they rest on more readings than the bundled ones. Pure.
 */
public final class SubRegionDensities {

    /** A sub-region's sampled densities ({@code tiers} as in wiki.json) and how many level readings they rest on. */
    public record Result(String tiers, int samples) {}

    /** Below this many readings the sample is too thin to show. */
    public static final int MIN_SAMPLES = 5;

    /** Adds the level counts of a world's spawn areas to {@code into} (sub-region name to {level to readings}). */
    public static void accumulate(
            AtlasData data, String world, Collection<SpawnArea> areas, Map<String, Map<Integer, Integer>> into) {
        if (data == null || world == null) return;
        for (SpawnArea a : areas) {
            if (a.levels().isEmpty()) continue;
            String name = data.subRegionAt(world, a.centerX(), a.centerZ());
            if (name == null) continue;
            Map<Integer, Integer> m = into.computeIfAbsent(name, k -> new TreeMap<>());
            a.levels().forEach((lv, n) -> m.merge(lv, n, Integer::sum));
        }
    }

    /** The sampled densities of every sub-region with at least {@value #MIN_SAMPLES} readings. */
    public static Map<String, Result> results(Map<String, Map<Integer, Integer>> levels) {
        Map<String, Result> out = new HashMap<>();
        levels.forEach((name, m) -> {
            int n = DensityBands.readings(m);
            if (n >= MIN_SAMPLES) out.put(name, new Result(DensityBands.tiers(m), n));
        });
        return out;
    }

    /** The densities to show for a sub-region: the sampled ones when they rest on more readings than the bundled ({@code bundledSamples}), else null. */
    public static Result better(Map<String, Result> live, String name, int bundledSamples) {
        Result r = live.get(name);
        return r != null && r.samples() > bundledSamples ? r : null;
    }

    private SubRegionDensities() {}
}
