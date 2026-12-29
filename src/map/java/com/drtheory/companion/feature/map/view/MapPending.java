package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.obs.api.Pending;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;

/** The "pending: 3 chests" line of the map: how many chests of the viewed world still lack their type. */
public final class MapPending {

    /** The status text for the world, "" when nothing is pending or the Pending switch is off. */
    private static String cached = "", cachedWorld;

    private static long cachedAt;
    public static final long RECOUNT_MS = 2000L;

    /** The status text for the world, "" when nothing is pending or the Pending switch is off (recounted at most every {@value #RECOUNT_MS} ms, not every frame). */
    public static String line(String world) {
        if (world == null || !MarkerFilter.pendingChestsOn()) return "";
        long now = System.currentTimeMillis();
        if (world.equals(cachedWorld) && now - cachedAt < RECOUNT_MS) return cached;
        cachedWorld = world;
        cachedAt = now;
        long perfT = Perf.start();
        try {
            return cached = count(world);
        } finally {
            Perf.end(MapPerfKeys.PENDING, perfT);
        }
    }

    private static String count(String world) {
        int chests = 0;
        for (Chest c : ChestLayer.chests(world)) if (Pending.chest(c) != null) chests++;
        return Pending.status(chests);
    }

    private MapPending() {}
}
