package com.drtheory.companion.feature.map.region.api;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionNames;
import com.drtheory.companion.feature.map.region.RegionPaint;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * The level ranges of the development view's regions and sub-regions (plan region-dev-view D3): the tier ranges of the spawn areas (mobs
 * and elites, {@link SpawnLevels}) whose centre lies in the region's chunks, merged per tier ("T2 Lv 24–38 · T3 Lv 41–44"). A range
 * can be switched off per region or sub-region ({@link RegionDev#isDisabled}); a region's own ranges are those of its chunks without a
 * sub-region plus the enabled ranges of its sub-regions, so switching a sub-region's range off lowers its region's. Pure.
 */
public final class RegionRanges {

    /** One tier's range of a region, and whether it counts. */
    public record Tier(int tier, SpawnLevels.Range range, boolean enabled) {}

    /** A spawn area as the ranges see it: its centre and its tier ranges ({@link SpawnLevels#ofArea}). */
    public record Source(double x, double z, List<SpawnLevels.Tiered> ranges) {}

    /** The computed ranges per region / sub-region key ({@link #key}), every tier with its enabled flag. */
    public static final class Result {
        private final Map<String, List<Tier>> byKey;

        Result(Map<String, List<Tier>> byKey) {
            this.byKey = byKey;
        }

        public static final Result EMPTY = new Result(Map.of());

        /** Every tier of the key, ascending, switched-off ones included. */
        public List<Tier> all(String area, String sub) {
            return byKey.getOrDefault(key(area, sub), List.of());
        }

        /** The enabled tiers of the key, as {@link SpawnLevels.Tiered}. */
        public List<SpawnLevels.Tiered> active(String area, String sub) {
            List<SpawnLevels.Tiered> l = new ArrayList<>();
            for (Tier t : all(area, sub)) if (t.enabled()) l.add(new SpawnLevels.Tiered(t.tier(), t.range()));
            return l;
        }

        public Map<String, List<Tier>> map() {
            return byKey;
        }
    }

    /** The lookup key of a region (sub null) or sub-region: lower case, the area in the region tab's spelling. */
    public static String key(String area, String sub) {
        String a = area == null ? "" : RegionNames.tabArea(area.trim()).toLowerCase(Locale.ROOT);
        String s = sub == null ? "" : sub.trim().toLowerCase(Locale.ROOT);
        return a + "|" + s;
    }

    /** The key of one switched-off range. */
    public static String offKey(String area, String sub, int tier) {
        return key(area, sub) + "#" + tier;
    }

    /** One entry per chunk, no landmarks (tests and the single-painting case). */
    public static Result compute(
            Map<Long, RegionPaint.Entry> chunks, List<Source> sources, Predicate<String> disabled) {
        Map<Long, List<RegionPaint.Entry>> l = new HashMap<>();
        chunks.forEach((k, e) -> l.put(k, List.of(e)));
        return computeAll(l, sources, disabled, k -> false);
    }

    /**
     * @param chunks   the dev view's all-heights entries per chunk (a chunk may hold several overlapping sub-regions; a spawn area counts for each)
     * @param sources  the spawn areas
     * @param disabled whether an {@link #offKey} is switched off
     * @param landmark whether a {@link #key} is a Landmark: it has ranges of its own but does not add to its region's
     */
    public static Result computeAll(
            Map<Long, List<RegionPaint.Entry>> chunks,
            List<Source> sources,
            Predicate<String> disabled,
            Predicate<String> landmark) {
        Map<String, TreeMap<Integer, int[]>> sub = new HashMap<>(), own = new HashMap<>();
        Map<String, String[]> names = new HashMap<>();
        for (Source s : sources) {
            if (s.ranges().isEmpty()) continue;
            List<RegionPaint.Entry> es =
                    chunks.get(RegionPaint.pack((int) Math.floor(s.x() / 16.0), (int) Math.floor(s.z() / 16.0)));
            if (es == null) continue;
            for (RegionPaint.Entry e : es) {
                if (e.area() == null || e.area().isBlank()) continue;
                boolean hasSub = e.subregion() != null && !e.subregion().isBlank();
                String k = key(e.area(), hasSub ? e.subregion() : null);
                names.putIfAbsent(k, new String[] {e.area(), hasSub ? e.subregion() : null});
                names.putIfAbsent(key(e.area(), null), new String[] {e.area(), null});
                TreeMap<Integer, int[]> m = (hasSub ? sub : own).computeIfAbsent(k, x -> new TreeMap<>());
                for (SpawnLevels.Tiered t : s.ranges())
                    widen(m, t.tier(), t.range().lo(), t.range().hi());
            }
        }
        Map<String, List<Tier>> out = new HashMap<>();
        Map<String, TreeMap<Integer, int[]>> areaRaw = new HashMap<>(own);
        sub.forEach((k, m) -> {
            String[] n = names.get(k);
            List<Tier> tiers = flag(m, n[0], n[1], disabled);
            out.put(k, tiers);
            if (landmark.test(k)) return;
            TreeMap<Integer, int[]> a = areaRaw.computeIfAbsent(key(n[0], null), x -> new TreeMap<>());
            for (Tier t : tiers)
                if (t.enabled()) widen(a, t.tier(), t.range().lo(), t.range().hi());
        });
        areaRaw.forEach((k, m) -> {
            String[] n = names.get(k);
            if (n != null) out.put(k, flag(m, n[0], null, disabled));
        });
        return new Result(out);
    }

    private static List<Tier> flag(TreeMap<Integer, int[]> m, String area, String sub, Predicate<String> disabled) {
        List<Tier> l = new ArrayList<>();
        m.forEach((tier, r) ->
                l.add(new Tier(tier, new SpawnLevels.Range(r[0], r[1]), !disabled.test(offKey(area, sub, tier)))));
        return l;
    }

    private static void widen(Map<Integer, int[]> m, int tier, int lo, int hi) {
        m.merge(tier, new int[] {lo, hi}, (p, q) -> new int[] {Math.min(p[0], q[0]), Math.max(p[1], q[1])});
    }

    /** "T2 Lv 24–38 · T3 Lv 41–44"; empty for no ranges. */
    public static String text(List<SpawnLevels.Tiered> ranges) {
        StringBuilder sb = new StringBuilder();
        for (SpawnLevels.Tiered t : ranges) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append('T').append(t.tier()).append(' ').append(t.range().label());
        }
        return sb.toString();
    }

    private RegionRanges() {}
}
