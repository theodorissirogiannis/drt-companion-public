package com.drtheory.companion.feature.map.obs.ores;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreExposure;
import com.drtheory.companion.feature.map.obs.ores.api.OreVein;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ore spots learned from the chunks the map scans: the glue between {@link com.drtheory.companion.feature.map.OreScanner} and the per-world {@link OreSet}. File {@code drt-companion/map/observations/<world>/ores.json}: loaded on
 * first use (so veins accumulate over sessions), rewritten at most every {@value #SAVE_MS} ms when changed, on
 * disconnect and on game exit. Main thread only.
 * <p>
 * Recording is on while the telemetry module captures; the scanners ask {@link #recording}
 * before they look for ore, so with both off the scan costs nothing extra.
 */
public final class OreTracker {

    private static final long SAVE_MS = 10_000L;

    private static final Map<String, OreSet> SETS = new HashMap<>();
    private static long lastSave;

    /** Whether chunk scans should look for ore now. */
    public static boolean recording() {
        return Session.saving();
    }

    /** A scanned chunk's exposed ore blocks (an empty list = no ore in it, which marks known veins there as mined). */
    public static void record(String world, int cx, int cz, List<OreExposure.OreBlock> found) {
        if (!MapWorld.observesNature(world)) return; // dungeons keep tiles only; Weferi Island no ores
        set(world).scanned(cx, cz, found, System.currentTimeMillis());
    }

    /** An ore block was broken at a position of the world ({@link OreSet#oreMined}); counted only while recording. */
    public static void oreMined(String world, String type, int x, int y, int z) {
        if (!MapWorld.observesNature(world) || type == null || !recording()) return;
        set(world).oreMined(type, x, y, z);
    }

    /** Saves changed sets every {@value #SAVE_MS} ms; called from the map tick. */
    public static void tick(long now) {
        if (now - lastSave < SAVE_MS) return;
        long perfT = Perf.start();
        lastSave = now;
        for (Map.Entry<String, OreSet> e : SETS.entrySet())
            if (e.getValue().dirty) OreStore.saveAsync(file(e.getKey()), e.getValue());
        Perf.end(MapPerfKeys.OBS_SAVE, perfT);
    }

    /** Writes the world's file now when it changed (before the pack export reads it, on disconnect / exit). */
    public static void save(String world) {
        OreSet s = world == null ? null : SETS.get(world);
        if (s != null && s.dirty) OreStore.save(file(world), s);
    }

    public static void saveAll() {
        for (String w : new ArrayList<>(SETS.keySet())) save(w);
    }

    /** The veins of a world (a snapshot list; the veins themselves are live). */
    public static List<OreVein> veins(String world) {
        return world == null ? List.of() : Collections.<OreVein>unmodifiableList(set(world).veins);
    }

    /** The change counter of a world's veins (the map's spatial index rebuilds when it moves). */
    public static long version(String world) {
        return world == null ? 0 : set(world).version();
    }

    private static OreSet set(String world) {
        OreSet s = SETS.computeIfAbsent(world, w -> OreStore.load(file(w), w));
        if (PackLayer.stale(PACK_MERGED, world)) { // the pack was attached or replaced since this world was last merged
            String pack = PackLayer.text(world, "ores.json");
            if (pack != null)
                try {
                    s.mergeUnder(OreStore.fromJson(pack, world));
                } catch (RuntimeException err) {
                    Failures.skipped("OreTracker.set", err);
                }
        }
        if (EXTRAS_MERGED.add(
                world)) { // the bundled supplement goes in once per launch, under the player's and the pack's veins
            String extra = OreExtras.text(world);
            if (extra != null)
                try {
                    s.mergeUnder(OreStore.fromJson(extra, world));
                } catch (RuntimeException err) {
                    Failures.skipped("OreTracker.set", err);
                }
        }
        return s;
    }

    private static final java.util.Set<String> EXTRAS_MERGED = new java.util.HashSet<>();

    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static File file(String world) {
        return new File(Session.baseDir(), "map/observations/" + world + "/ores.json");
    }

    private OreTracker() {}
}
