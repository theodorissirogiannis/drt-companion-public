package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * Where the map hover and the Wiki's Regions tab get a region's level ranges (plan region-dev-view D4): live from the development view
 * when this machine has one with chunks ({@link RegionDev}, computed on a background thread from the spawn areas, {@link RegionRanges}),
 * else from the baked file that ships in the jar ({@code assets/drtcompanion/map/region_ranges.json}, made by
 * {@code scripts/map/bake_region_ranges.py} from {@code regions-dev-ranges.json}, which the live computation writes next to the dev view).
 * Never throws; no data is an empty list.
 */
public final class RegionRangeFeed {

    public static final String RESOURCE = "/assets/drtcompanion/map/region_ranges.json";

    private record Live(String world, int key, RegionRanges.Result result) {}

    private static final Map<String, Live> LIVE = new HashMap<>();
    private static final AtomicBoolean BUILDING = new AtomicBoolean();
    private static final ExecutorService POOL =
            Workers.register("drt-region-ranges", "map", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-region-ranges");
                t.setDaemon(true);
                return t;
            }));
    private static volatile Map<String, List<SpawnLevels.Tiered>> baked;

    // ------------------------------------------------------------------ baked format

    public static final Schema SCHEMA = Schema.of(1);

    /** The file the bake script produces: {@code {"version":1,"ranges":{"area|sub":[[tier,lo,hi],...]}}}, enabled ranges only. */
    public static String toBakedJson(Map<String, List<SpawnLevels.Tiered>> ranges) {
        JsonObject o = SCHEMA.header();
        JsonObject r = new JsonObject();
        new TreeMap<>(ranges).forEach((k, l) -> {
            if (l.isEmpty()) return;
            JsonArray a = new JsonArray();
            for (SpawnLevels.Tiered t : l) {
                JsonArray x = new JsonArray();
                x.add(t.tier());
                x.add(t.range().lo());
                x.add(t.range().hi());
                a.add(x);
            }
            r.add(k, a);
        });
        o.add("ranges", r);
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses the baked file; a damaged file or row gives less, never an exception. */
    public static Map<String, List<SpawnLevels.Tiered>> parseBaked(String json) {
        Map<String, List<SpawnLevels.Tiered>> out = new HashMap<>();
        try {
            JsonObject r = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("ranges");
            for (Map.Entry<String, JsonElement> e : r.entrySet()) {
                List<SpawnLevels.Tiered> l = new ArrayList<>();
                try {
                    for (JsonElement t : e.getValue().getAsJsonArray()) {
                        JsonArray a = t.getAsJsonArray();
                        int lo = a.get(1).getAsInt(), hi = a.get(2).getAsInt();
                        l.add(new SpawnLevels.Tiered(
                                a.get(0).getAsInt(), new SpawnLevels.Range(Math.min(lo, hi), Math.max(lo, hi))));
                    }
                } catch (RuntimeException err) {
                    Failures.skipped("RegionRangeFeed.parseBaked", err);
                    continue;
                }
                if (!l.isEmpty()) out.put(e.getKey(), l);
            }
        } catch (RuntimeException err) {
            Failures.skipped("RegionRangeFeed.parseBaked#2", err);
            // empty
        }
        return out;
    }

    /** The ranges of a computed result as the baked file keeps them (enabled tiers only). */
    public static Map<String, List<SpawnLevels.Tiered>> activeOf(RegionRanges.Result r) {
        return activeOf(r, k -> false);
    }

    /** As {@link #activeOf(RegionRanges.Result)}, leaving out the keys {@code skip} accepts (Landmarks never reach players). */
    public static Map<String, List<SpawnLevels.Tiered>> activeOf(RegionRanges.Result r, Predicate<String> skip) {
        Map<String, List<SpawnLevels.Tiered>> out = new HashMap<>();
        r.map().forEach((k, tiers) -> {
            if (skip.test(k)) return;
            List<SpawnLevels.Tiered> l = new ArrayList<>();
            for (RegionRanges.Tier t : tiers) if (t.enabled()) l.add(new SpawnLevels.Tiered(t.tier(), t.range()));
            if (!l.isEmpty()) out.put(k, l);
        });
        return out;
    }

    private static Map<String, List<SpawnLevels.Tiered>> baked() {
        Map<String, List<SpawnLevels.Tiered>> b = baked;
        if (b == null) {
            baked = b = parseBaked(BundledJson.text(RESOURCE, "{}"));
        }
        return b;
    }

    /** Tests: replaces the baked data. */
    public static void setBaked(Map<String, List<SpawnLevels.Tiered>> m) {
        baked = m;
    }

    // ------------------------------------------------------------------ lookup

    /** The ranges to show for a region (sub null) or sub-region of a world: the dev view's when it has chunks, else the baked ones. */
    public static List<SpawnLevels.Tiered> ranges(String world, String area, String sub) {
        if (world == null || area == null) return List.of();
        RegionDev dev = RegionDevStore.get(world);
        if (!dev.isEmpty())
            return dev.isLandmark(RegionRanges.key(area, sub))
                    ? List.of()
                    : live(world).active(area, sub); // a Landmark is a Dev view thing
        return baked().getOrDefault(RegionRanges.key(area, sub), List.of());
    }

    /** "T2 Lv 24–38  ·  T3 Lv 41–44", or empty. */
    public static String text(String world, String area, String sub) {
        return RegionRanges.text(ranges(world, area, sub));
    }

    /** The development view's computed ranges (all tiers with their switches): the last finished build, a new one starts when the view changed. */
    public static RegionRanges.Result live(String world) {
        RegionDev dev = RegionDevStore.get(world);
        int key = dev.version() * 31 + SpawnLayer.rangeVersion(world);
        Live l;
        synchronized (LIVE) {
            l = LIVE.get(world);
        }
        if ((l == null || l.key() != key) && BUILDING.compareAndSet(false, true)) {
            POOL.execute(() -> {
                try {
                    RegionRanges.Result r = RegionRanges.computeAll(
                            dev.paint().effectiveAll(null),
                            SpawnLayer.rangeSources(world),
                            dev::isDisabled,
                            dev::isLandmark);
                    synchronized (LIVE) {
                        LIVE.put(world, new Live(world, key, r));
                    }
                    AtomicFiles.tryWrite(RegionDevStore.rangesFile(world), toBakedJson(activeOf(r, dev::isLandmark)));
                } catch (RuntimeException err) {
                    Failures.boundary("RegionRangeFeed.live", err);
                    // the next call tries again
                } finally {
                    BUILDING.set(false);
                }
            });
        }
        return l == null ? RegionRanges.Result.EMPTY : l.result();
    }

    private RegionRangeFeed() {}
}
