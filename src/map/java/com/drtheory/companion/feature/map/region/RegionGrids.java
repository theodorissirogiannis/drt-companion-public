package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * The {@link RegionGrid} of each map world, held for the session: read from {@code map/observations/<world>/regions.jsonl}
 * on a daemon thread the first time a world is asked for, then fed live by {@code RegionLog} as new samples are written
 * (so the outlines grow while you play without re-reading the file). The map overlay and the minimap read it through
 * {@link #get}; an empty grid is returned until the file is read.
 */
public final class RegionGrids {

    private static final Map<String, RegionGrid> GRIDS = new HashMap<>();
    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    public static synchronized RegionGrid get(String world) {
        if (world == null) return new RegionGrid();
        RegionGrid g = GRIDS.get(world);
        if (g != null) {
            if (PackLayer.stale(
                    PACK_MERGED,
                    world)) { // the pack was attached or replaced: its samples go in again (on a daemon thread, like
                // the first read)
                String pack = PackLayer.text(world, "regions.jsonl");
                if (pack != null) {
                    Thread t = new Thread(() -> g.merge(RegionGrid.fromText(pack)), "drt-map-region-grid");
                    t.setDaemon(true);
                    t.start();
                }
            }
            return g;
        }
        final RegionGrid live = new RegionGrid();
        GRIDS.put(world, live);
        PackLayer.stale(PACK_MERGED, world); // (this first read merges the pack itself)
        File f = new File(Session.baseDir(), "map/observations/" + world + "/regions.jsonl");
        String pack = PackLayer.text(world, "regions.jsonl");
        Thread t = new Thread(
                () -> {
                    if (pack != null) live.merge(RegionGrid.fromText(pack)); // the pack is the lowest layer
                    live.merge(RegionGrid.load(f.toPath()));
                },
                "drt-map-region-grid");
        t.setDaemon(true);
        t.start();
        return live;
    }

    /** A region sample just written to regions.jsonl. */
    public static void add(String world, String area, String region, String zone, int x, int y, int z) {
        get(world).add(area, region, zone, x, y, z);
    }

    private RegionGrids() {}
}
