package com.drtheory.companion.feature.map.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * The generic sub-region of the paint tool (plan region-dev-view D5): "{@code <Region> (general)}", the chunks of a region that no
 * sub-region covers. Paint mode only. {@link #fill} lists what to paint: the region's chunks that carry no sub-region yet, and the empty
 * chunks that lie between the region's own chunks (inside its extent along both the row and the column). Pure.
 */
public final class RegionGeneral {

    /** Cap on the chunks one fill adds (a leaky outline cannot flood the world). */
    public static final int CAP = 200_000;

    private static final String SUFFIX = " (general)";

    /** "Dark Oak Forest (general)". */
    public static String name(String area) {
        return area + SUFFIX;
    }

    public static boolean isGeneral(String sub) {
        return sub != null && sub.endsWith(SUFFIX);
    }

    /** One entry per chunk, no landmarks (tests). */
    public static Map<Long, RegionPaint.Entry> fill(Map<Long, RegionPaint.Entry> chunks, long now) {
        Map<Long, List<RegionPaint.Entry>> l = new HashMap<>();
        chunks.forEach((k, e) -> l.put(k, List.of(e)));
        return fillAll(l, now, e -> false, null);
    }

    /** {@link #fillAll(Map, long, java.util.function.Predicate, String)} for every region. */
    public static Map<Long, RegionPaint.Entry> fillAll(
            Map<Long, List<RegionPaint.Entry>> chunks, long now, Predicate<RegionPaint.Entry> landmark) {
        return fillAll(chunks, now, landmark, null);
    }

    /**
     * The entries to paint so every gap of a region is its general sub-region. {@code chunks} are the dev view's all-heights entries per chunk.
     * A chunk that holds only the region itself (no sub-region of it; a landmark is not one) becomes general; sub-regions are never changed;
     * an empty chunk that two regions both enclose is left alone. Landmarks do not count as the region's extent. The caller replaces a chunk's
     * region-only entry when the result has one for that chunk. A non-null {@code onlyArea} keeps only that region's general chunks (the
     * paint tool fills the selected region alone); the other regions still count, so a gap two regions enclose stays empty.
     */
    public static Map<Long, RegionPaint.Entry> fillAll(
            Map<Long, List<RegionPaint.Entry>> chunks,
            long now,
            Predicate<RegionPaint.Entry> landmark,
            String onlyArea) {
        Map<Long, RegionPaint.Entry> out = new HashMap<>();
        Map<String, String> display = new TreeMap<>();
        Map<String, Map<Integer, int[]>> rows = new HashMap<>(),
                cols = new HashMap<>(); // area -> row z -> {minX, maxX}; area -> column x -> {minZ, maxZ}
        for (Map.Entry<Long, List<RegionPaint.Entry>> ce : chunks.entrySet()) {
            long pos = ce.getKey();
            int cx = RegionPaint.cx(pos), cz = RegionPaint.cz(pos);
            for (RegionPaint.Entry en : ce.getValue()) {
                if (en.area() == null || en.area().isBlank() || landmark.test(en)) continue;
                String a = en.area().trim().toLowerCase(Locale.ROOT);
                display.putIfAbsent(a, en.area());
                rows.computeIfAbsent(a, k -> new HashMap<>()).merge(cz, new int[] {cx, cx}, (p, q) ->
                        new int[] {Math.min(p[0], q[0]), Math.max(p[1], q[1])});
                cols.computeIfAbsent(a, k -> new HashMap<>()).merge(cx, new int[] {cz, cz}, (p, q) ->
                        new int[] {Math.min(p[0], q[0]), Math.max(p[1], q[1])});
                boolean regionOnly = en.subregion() == null || en.subregion().isBlank();
                if (!regionOnly) continue;
                boolean hasSub = false;
                for (RegionPaint.Entry o : ce.getValue())
                    if (o != en
                            && !landmark.test(o)
                            && o.area() != null
                            && o.area().equalsIgnoreCase(en.area())
                            && o.subregion() != null
                            && !o.subregion().isBlank()) hasSub = true;
                if (!hasSub) out.put(pos, new RegionPaint.Entry(en.area(), name(en.area()), now, null, null));
            }
        }
        Map<Long, String> claim = new HashMap<>();
        Set<Long> ambiguous = new HashSet<>();
        for (String a : display.keySet()) {
            Map<Integer, int[]> colRange = cols.get(a);
            for (Map.Entry<Integer, int[]> row : rows.get(a).entrySet()) {
                int z = row.getKey();
                for (int x = row.getValue()[0] + 1; x < row.getValue()[1]; x++) {
                    long pos = RegionPaint.pack(x, z);
                    if (chunks.containsKey(pos)) continue;
                    int[] c = colRange.get(x);
                    if (c == null || z <= c[0] || z >= c[1]) continue;
                    if (claim.putIfAbsent(pos, a) != null) ambiguous.add(pos);
                    if (claim.size() >= CAP) break;
                }
            }
        }
        for (Map.Entry<Long, String> c : claim.entrySet()) {
            if (ambiguous.contains(c.getKey())) continue;
            String area = display.get(c.getValue());
            out.put(c.getKey(), new RegionPaint.Entry(area, name(area), now, null, null));
        }
        if (onlyArea != null) out.values().removeIf(e -> !RegionSelection.matches(onlyArea, null, e.area(), null));
        return out;
    }

    /** The general sub-region names of the given areas, for the paint panel's list. */
    public static List<String[]> rows(Iterable<String> areas) {
        List<String[]> l = new ArrayList<>();
        for (String a : areas) if (a != null && !a.isBlank()) l.add(new String[] {a, name(a)});
        return l;
    }

    private RegionGeneral() {}
}
