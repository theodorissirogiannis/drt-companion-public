package com.drtheory.companion.feature.map.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Sub-regions the owner painted on the map, chunk by chunk (16 x 16 blocks), for the places that cannot all be walked.
 * Each chunk holds at most one {@link Entry} per height band: the "all heights" entry, plus optional entries limited to
 * a Y range (Avalon sub-regions can differ by elevation). Saved as {@code regions-painted.json} by {@link RegionPaintStore};
 * in game samples ({@link RegionGrid}) outrank it ({@link RegionMerge}). Thread-safe, pure (no Minecraft types).
 */
public final class RegionPaint {

    /** What a chunk was painted as. {@code subregion} null = the area only; {@code yMin / yMax} both null = every height. */
    public record Entry(String area, String subregion, long ts, Integer yMin, Integer yMax) {

        public boolean allY() {
            return yMin == null || yMax == null;
        }

        /** Same height band (both all-heights, or the same range). */
        public boolean sameBand(Integer oMin, Integer oMax) {
            boolean oAll = oMin == null || oMax == null;
            return allY() ? oAll : !oAll && yMin.equals(oMin) && yMax.equals(oMax);
        }

        public boolean contains(int y) {
            return !allY() && y >= yMin && y <= yMax;
        }

        /** "Area › Sub-region", or just the area. */
        public String label() {
            boolean sub = subregion != null && !subregion.isBlank();
            return (area == null ? "" : area) + (sub ? (area == null || area.isBlank() ? "" : " › ") + subregion : "");
        }
    }

    private final Map<Long, List<Entry>> chunks = new HashMap<>();
    private final boolean multi;
    private int version;

    public RegionPaint() {
        this(false);
    }

    /**
     * With {@code multi} a chunk may hold several entries of the same height band as long as their names differ (the development view's
     * overlapping sub-regions, plan region-dev-view D8); without it a band holds one entry, as the painted regions always did.
     */
    public RegionPaint(boolean multi) {
        this.multi = multi;
    }

    public boolean multi() {
        return multi;
    }

    private static boolean sameName(Entry a, Entry b) {
        return Objects.equals(a.area(), b.area()) && Objects.equals(a.subregion(), b.subregion());
    }

    public static long pack(int cx, int cz) {
        return RegionGrid.pack(cx, cz);
    }

    public static int cx(long pos) {
        return RegionGrid.unpackX(pos);
    }

    public static int cz(long pos) {
        return RegionGrid.unpackZ(pos);
    }

    /** Paints a chunk; replaces the entry of the same height band. */
    public synchronized void paint(long pos, Entry e) {
        List<Entry> l = new ArrayList<>(chunks.getOrDefault(pos, List.of()));
        l.removeIf(o -> o.sameBand(e.yMin(), e.yMax()) && (!multi || sameName(o, e)));
        l.add(e);
        chunks.put(pos, List.copyOf(l));
        version++;
    }

    /** Removes the entry of the given height band (null, null = the all-heights one); false when there was none. */
    public synchronized boolean erase(long pos, Integer yMin, Integer yMax) {
        List<Entry> have = chunks.get(pos);
        if (have == null) return false;
        List<Entry> l = new ArrayList<>(have);
        if (!l.removeIf(o -> o.sameBand(yMin, yMax))) return false;
        if (l.isEmpty()) chunks.remove(pos);
        else chunks.put(pos, List.copyOf(l));
        version++;
        return true;
    }

    /** Removes the entries of the band with that name (multi paintings); false when there was none. */
    public synchronized boolean erase(long pos, Integer yMin, Integer yMax, String area, String sub) {
        List<Entry> have = chunks.get(pos);
        if (have == null) return false;
        List<Entry> l = new ArrayList<>(have);
        if (!l.removeIf(
                o -> o.sameBand(yMin, yMax) && Objects.equals(o.area(), area) && Objects.equals(o.subregion(), sub)))
            return false;
        if (l.isEmpty()) chunks.remove(pos);
        else chunks.put(pos, List.copyOf(l));
        version++;
        return true;
    }

    /** Every entry that applies to a chunk at height {@code y}: the all-heights ones and, with a {@code y}, the bands containing it. */
    public synchronized List<Entry> lookupAll(int cx, int cz, Integer y) {
        return applying(chunks.get(pack(cx, cz)), y);
    }

    private static List<Entry> applying(List<Entry> l, Integer y) {
        if (l == null) return List.of();
        List<Entry> out = new ArrayList<>();
        for (Entry e : l) if (e.allY() || (y != null && e.contains(y))) out.add(e);
        return out;
    }

    /** Every painted chunk with all the entries that apply at {@code y} (see {@link #lookupAll}). */
    public synchronized Map<Long, List<Entry>> effectiveAll(Integer y) {
        Map<Long, List<Entry>> out = new HashMap<>();
        chunks.forEach((pos, l) -> {
            List<Entry> a = applying(l, y);
            if (!a.isEmpty()) out.put(pos, a);
        });
        return out;
    }

    /**
     * The painted value for a chunk at height {@code y}: the band entry containing it, else the all-heights entry; with
     * {@code y} null (the surface, no band) only the all-heights entry.
     */
    public synchronized Entry lookup(int cx, int cz, Integer y) {
        List<Entry> l = chunks.get(pack(cx, cz));
        return pick(l, y);
    }

    static Entry pick(List<Entry> l, Integer y) {
        if (l == null) return null;
        Entry all = null;
        for (Entry e : l) {
            if (e.allY()) all = e;
            else if (y != null && e.contains(y)) return e;
        }
        return all;
    }

    /** All entries of a chunk (a copy; empty when none). */
    public synchronized List<Entry> get(long pos) {
        return chunks.getOrDefault(pos, List.of());
    }

    /** Replaces a chunk's entries wholesale (undo / redo); an empty list removes the chunk. */
    public synchronized void set(long pos, List<Entry> entries) {
        if (entries.isEmpty()) chunks.remove(pos);
        else chunks.put(pos, List.copyOf(entries));
        version++;
    }

    public synchronized int size() {
        return chunks.size();
    }

    /** Changes with every edit (a cache key for the overlay). */
    public synchronized int version() {
        return version;
    }

    /** A copy of everything (entries are immutable), for saving off-thread. */
    public synchronized Map<Long, List<Entry>> snapshot() {
        return new HashMap<>(chunks);
    }

    /** Every painted chunk with the entry that applies at {@code y} (see {@link #lookup}); chunks with none are left out. */
    public synchronized Map<Long, Entry> effective(Integer y) {
        Map<Long, Entry> out = new HashMap<>();
        chunks.forEach((pos, l) -> {
            Entry e = pick(l, y);
            if (e != null) out.put(pos, e);
        });
        return out;
    }

    /** Adds what the other has where this has nothing for that chunk and band (the pack is the lowest layer). */
    public void mergeUnder(RegionPaint o) {
        if (o == this) return;
        Map<Long, List<Entry>> theirs = o.snapshot();
        synchronized (this) {
            theirs.forEach((pos, l) -> {
                for (Entry e : l) {
                    boolean has = false;
                    for (Entry m : chunks.getOrDefault(pos, List.of())) if (m.sameBand(e.yMin(), e.yMax())) has = true;
                    if (!has) {
                        List<Entry> n = new ArrayList<>(chunks.getOrDefault(pos, List.of()));
                        n.add(e);
                        chunks.put(pos, List.copyOf(n));
                    }
                }
            });
            version++;
        }
    }
}
