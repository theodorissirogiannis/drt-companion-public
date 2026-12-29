package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.CaptureRows;
import com.drtheory.companion.core.io.Jsonl;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;

/**
 * Where each sub-region of DR's region tab has been seen: a coarse occupancy grid of 4 x 4-block cells per
 * (area, region, zone) with the height range of the samples in each cell, built from the {@code region_sample} rows of
 * {@code regions.jsonl} (the server sends no bounds, so this is learned from where you walked). Outlines come from the
 * grid at a coarser step ({@value #OUTLINE_SHIFT} cell bits = 16 blocks by default) so the sparse trail of samples joins
 * into one blob; a block of the outline is drawn when any of its cells holds a sample, so the border is at most about
 * one step wider than the walked ground. Thread-safe (the file is read off-thread while play adds samples). Pure.
 */
public final class RegionGrid {

    /** A cell is 4 x 4 blocks. */
    public static final int CELL_SHIFT = 2;
    /** Extra bits of the outline step: 16-block squares. */
    public static final int OUTLINE_SHIFT = 2;

    /** One sub-region: the area ("Cyrene"), the region ("Cyrene Plains") and the zone type ("safe", "wild" ...), any may be null. */
    public record Key(String area, String region, String zone) {

        /** "Cyrene › Cyrene Plains", skipping parts the tab didn't show (the zone is the border colour, not text). */
        public String label() {
            StringBuilder sb = new StringBuilder();
            for (String p : new String[] {area, region}) {
                if (p == null || p.isBlank()) continue;
                if (sb.length() > 0) sb.append(" › ");
                sb.append(p);
            }
            return sb.toString();
        }

        /** The name drawn on the map: the region when there is one, else the area. */
        public String shortName() {
            return region != null && !region.isBlank() ? region : area == null ? "" : area;
        }
    }

    /** What the samples in one cell say: their height range and how many there were. */
    public static final class Cell {
        public int minY, maxY, n;
    }

    /** An outline segment in block coordinates (axis-aligned). */
    public record Seg(int x0, int z0, int x1, int z1) {}

    private final Map<Key, Map<Long, Cell>> regions = new LinkedHashMap<>();
    private int version;

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    private static int cx(long k) {
        return (int) (k >> 32);
    }

    private static int cz(long k) {
        return (int) k;
    }

    /** Packs two ints (cell, square or chunk coordinates) into one map key. */
    public static long pack(int a, int b) {
        return key(a, b);
    }

    public static int unpackX(long k) {
        return cx(k);
    }

    public static int unpackZ(long k) {
        return cz(k);
    }

    public synchronized void add(String area, String region, String zone, int x, int y, int z) {
        if ((area == null || area.isBlank()) && (region == null || region.isBlank())) return;
        Map<Long, Cell> cells =
                regions.computeIfAbsent(new Key(intern(area), intern(region), intern(zone)), k -> new HashMap<>());
        Cell c = cells.get(key(x >> CELL_SHIFT, z >> CELL_SHIFT));
        if (c == null) {
            c = new Cell();
            c.minY = c.maxY = y;
            cells.put(key(x >> CELL_SHIFT, z >> CELL_SHIFT), c);
            version++;
        } else if (y < c.minY || y > c.maxY) {
            c.minY = Math.min(c.minY, y);
            c.maxY = Math.max(c.maxY, y);
            version++;
        }
        c.n++;
    }

    private static String intern(String s) {
        return s == null ? null : s.intern();
    }

    /** Adds one jsonl row when it is a {@code region_sample} with a position; false for any other line. */
    public boolean addLine(String line) {
        if (line.indexOf("region_sample") < 0 || !RegionRows.keep(line)) return false;
        JsonObject o = CaptureRows.object(line);
        if (o == null || !o.has("x") || !o.has("z")) return false;
        try {
            add(
                    str(o, "area"),
                    str(o, "region"),
                    str(o, "zone"),
                    o.get("x").getAsInt(),
                    o.has("y") ? o.get("y").getAsInt() : 0,
                    o.get("z").getAsInt());
            return true;
        } catch (RuntimeException e) {
            return false; // a field of the wrong type: the row is skipped
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    /** Reads a regions.jsonl (a missing file gives an empty grid). */
    public static RegionGrid load(Path file) {
        RegionGrid g = new RegionGrid();
        Jsonl.each(file, g::addLine);
        return g;
    }

    /** Reads regions.jsonl text (a pack's copy); blank / broken lines are skipped. */
    public static RegionGrid fromText(String text) {
        RegionGrid g = new RegionGrid();
        if (text != null) for (String line : text.split("\\R")) g.addLine(line);
        return g;
    }

    /** Adds everything of the other grid (cells union, height ranges widen, counts add). */
    public void merge(RegionGrid o) {
        if (o == this) return;
        Map<Key, Map<Long, Cell>> copy;
        synchronized (o) {
            copy = new LinkedHashMap<>();
            o.regions.forEach((k, cells) -> {
                Map<Long, Cell> m = new HashMap<>();
                cells.forEach((ck, c) -> {
                    Cell d = new Cell();
                    d.minY = c.minY;
                    d.maxY = c.maxY;
                    d.n = c.n;
                    m.put(ck, d);
                });
                copy.put(k, m);
            });
        }
        synchronized (this) {
            copy.forEach((k, cells) -> {
                Map<Long, Cell> mine = regions.computeIfAbsent(k, kk -> new HashMap<>());
                cells.forEach((ck, c) -> {
                    Cell m = mine.get(ck);
                    if (m == null) mine.put(ck, c);
                    else {
                        m.minY = Math.min(m.minY, c.minY);
                        m.maxY = Math.max(m.maxY, c.maxY);
                        m.n += c.n;
                    }
                });
            });
            version++;
        }
    }

    /** Changes whenever a cell appears or its height range widens (a cache key for outlines). */
    public synchronized int version() {
        return version;
    }

    public synchronized List<Key> keys() {
        return new ArrayList<>(regions.keySet());
    }

    public synchronized int cellCount() {
        int n = 0;
        for (Map<Long, Cell> c : regions.values()) n += c.size();
        return n;
    }

    private static boolean fits(Cell c, Integer yMin, Integer yMax) {
        return yMin == null || yMax == null || (c.maxY >= yMin && c.minY <= yMax);
    }

    /**
     * The sub-region at a block: the one whose cell holds it, else the nearest cell within {@code maxBlocks}; null when none.
     * Cells are hashed, so each probe is one map read.
     */
    public synchronized Key keyAt(int x, int z, int maxBlocks) {
        int cells = (maxBlocks >> CELL_SHIFT) + 1, bx = x >> CELL_SHIFT, bz = z >> CELL_SHIFT;
        Key best = null;
        long bestD = Long.MAX_VALUE;
        for (Map.Entry<Key, Map<Long, Cell>> e : regions.entrySet()) {
            for (int dz = -cells; dz <= cells; dz++) {
                for (int dx = -cells; dx <= cells; dx++) {
                    if (!e.getValue().containsKey(key(bx + dx, bz + dz))) continue;
                    long cxm = ((long) (bx + dx) << CELL_SHIFT) + (1 << CELL_SHIFT) / 2,
                            czm = ((long) (bz + dz) << CELL_SHIFT) + (1 << CELL_SHIFT) / 2;
                    long d = (cxm - x) * (cxm - x) + (czm - z) * (czm - z);
                    if (d < bestLimit(maxBlocks) && d < bestD) {
                        bestD = d;
                        best = e.getKey();
                    }
                }
            }
        }
        return best;
    }

    private static long bestLimit(int maxBlocks) {
        return (long) maxBlocks * maxBlocks + 1;
    }

    /**
     * The border of a sub-region as axis-aligned segments in blocks: the occupied squares of {@code 2^(CELL_SHIFT + shift)}
     * blocks (a square is occupied when any cell in it holds a sample whose heights overlap [yMin, yMax]; both null = any
     * height), with every edge between an occupied and an empty square, collinear runs joined.
     */
    public synchronized List<Seg> outline(Key k, int shift, Integer yMin, Integer yMax) {
        Map<Long, Cell> cells = regions.get(k);
        if (cells == null) return List.of();
        Set<Long> sq = new HashSet<>();
        for (Map.Entry<Long, Cell> e : cells.entrySet()) {
            if (fits(e.getValue(), yMin, yMax)) sq.add(key(cx(e.getKey()) >> shift, cz(e.getKey()) >> shift));
        }
        return outlineOfSquares(sq, 1 << (CELL_SHIFT + shift));
    }

    /**
     * The border of a set of squares of {@code size} blocks (keys from {@link #pack} of the square coordinates) as
     * axis-aligned segments in blocks, collinear runs joined. Shared by the sample outlines and the painted chunks.
     */
    public static List<Seg> outlineOfSquares(Set<Long> sq, int size) {
        // horizontal edges by z line -> square columns; vertical edges by x line -> square rows
        Map<Integer, TreeMap<Integer, Boolean>> hor = new HashMap<>(), ver = new HashMap<>();
        for (long s : sq) {
            int sx = cx(s), sz = cz(s);
            if (!sq.contains(key(sx, sz - 1)))
                hor.computeIfAbsent(sz * size, z -> new TreeMap<>()).put(sx, true);
            if (!sq.contains(key(sx, sz + 1)))
                hor.computeIfAbsent((sz + 1) * size, z -> new TreeMap<>()).put(sx, true);
            if (!sq.contains(key(sx - 1, sz)))
                ver.computeIfAbsent(sx * size, x -> new TreeMap<>()).put(sz, true);
            if (!sq.contains(key(sx + 1, sz)))
                ver.computeIfAbsent((sx + 1) * size, x -> new TreeMap<>()).put(sz, true);
        }
        List<Seg> out = new ArrayList<>();
        hor.forEach((z, cols) -> runs(cols, (a, b) -> out.add(new Seg(a * size, z, (b + 1) * size, z))));
        ver.forEach((x, rows) -> runs(rows, (a, b) -> out.add(new Seg(x, a * size, x, (b + 1) * size))));
        return out;
    }

    private static void runs(TreeMap<Integer, Boolean> idx, BiConsumer<Integer, Integer> run) {
        Integer start = null, prev = null;
        for (int i : idx.keySet()) {
            if (start == null) start = prev = i;
            else if (i == prev + 1) prev = i;
            else {
                run.accept(start, prev);
                start = prev = i;
            }
        }
        if (start != null) run.accept(start, prev);
    }

    private int chunkVersion = -1;
    private Integer chunkYMin, chunkYMax;
    private Map<Long, Key> chunkCache = Map.of();

    /**
     * Which sub-region the samples say each 16 x 16 chunk belongs to (the key with most samples in the chunk's 16 cells; cells
     * whose heights miss [yMin, yMax] are skipped, both null = any). Cached per grid version and height range; the map is
     * never changed after it is returned, so it can be read from the render thread without a lock.
     */
    public synchronized Map<Long, Key> chunkMap(Integer yMin, Integer yMax) {
        if (chunkVersion == version && Objects.equals(chunkYMin, yMin) && Objects.equals(chunkYMax, yMax))
            return chunkCache;
        Map<Long, Key> best = new HashMap<>();
        Map<Long, Integer> bestN = new HashMap<>();
        for (Map.Entry<Key, Map<Long, Cell>> e : regions.entrySet()) {
            Map<Long, Integer> sums = new HashMap<>();
            for (Map.Entry<Long, Cell> c : e.getValue().entrySet()) {
                if (!fits(c.getValue(), yMin, yMax)) continue;
                sums.merge(key(cx(c.getKey()) >> 2, cz(c.getKey()) >> 2), c.getValue().n, Integer::sum);
            }
            for (Map.Entry<Long, Integer> s : sums.entrySet()) {
                Integer have = bestN.get(s.getKey());
                if (have == null || s.getValue() > have) {
                    best.put(s.getKey(), e.getKey());
                    bestN.put(s.getKey(), s.getValue());
                }
            }
        }
        chunkVersion = version;
        chunkYMin = yMin;
        chunkYMax = yMax;
        chunkCache = best;
        return best;
    }

    /** The centre of the sub-region's cells (block coordinates) as {x, z}, or null without cells at that height. */
    public synchronized double[] centroid(Key k, Integer yMin, Integer yMax) {
        Map<Long, Cell> cells = regions.get(k);
        if (cells == null) return null;
        double sx = 0, sz = 0;
        int n = 0;
        for (Map.Entry<Long, Cell> e : cells.entrySet()) {
            if (!fits(e.getValue(), yMin, yMax)) continue;
            sx += ((long) cx(e.getKey()) << CELL_SHIFT) + 2;
            sz += ((long) cz(e.getKey()) << CELL_SHIFT) + 2;
            n++;
        }
        return n == 0 ? null : new double[] {sx / n, sz / n};
    }
}
