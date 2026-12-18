package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A bucket grid over the world's x / z plane for "what is inside this rectangle": items (points or boxes, in block
 * coordinates, inclusive) are filed in every cell of {@value #DEFAULT_SHIFT}-shifted size (256 blocks) they touch, so a
 * query reads only the cells the rectangle covers instead of every item. Pure (no Minecraft types), no allocation per query.
 * <p>
 * Items are told apart by identity. {@link #add} / {@link #move} / {@link #remove} update it incrementally;
 * {@link VersionedIndex} rebuilds one lazily when the owning set's version changes. A query reports each item once even when
 * it spans several cells (an item is reported from the first covered cell of the query it lies in). Negative coordinates
 * work (cells are floor-divided).
 */
public final class SpatialIndex<T> {

    public static final int DEFAULT_SHIFT = 8;

    private record Box(int x0, int z0, int x1, int z1) {}

    private final int shift;
    private final Map<Long, List<T>> cells = new HashMap<>();
    private final Map<T, Box> boxes = new IdentityHashMap<>();
    /** Items looked at by queries so far (tests: a query reads only the buckets it covers). */
    long examined;

    public SpatialIndex() {
        this(DEFAULT_SHIFT);
    }

    public SpatialIndex(int shift) {
        this.shift = shift;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public int size() {
        return boxes.size();
    }

    /** Files a point. */
    public void add(T item, int x, int z) {
        add(item, x, z, x, z);
    }

    /** Files a box (inclusive corners); an item already in the index is moved. */
    public void add(T item, int x0, int z0, int x1, int z1) {
        if (boxes.containsKey(item)) remove(item);
        Box b = new Box(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1));
        boxes.put(item, b);
        int cx1 = b.x1 >> shift, cz1 = b.z1 >> shift;
        for (int cx = b.x0 >> shift; cx <= cx1; cx++) {
            for (int cz = b.z0 >> shift; cz <= cz1; cz++)
                cells.computeIfAbsent(key(cx, cz), k -> new ArrayList<>(4)).add(item);
        }
    }

    /** Moves an item to a new point / box (files it when it is new). */
    public void move(T item, int x0, int z0, int x1, int z1) {
        add(item, x0, z0, x1, z1);
    }

    public boolean remove(T item) {
        Box b = boxes.remove(item);
        if (b == null) return false;
        int cx1 = b.x1 >> shift, cz1 = b.z1 >> shift;
        for (int cx = b.x0 >> shift; cx <= cx1; cx++) {
            for (int cz = b.z0 >> shift; cz <= cz1; cz++) {
                long k = key(cx, cz);
                List<T> l = cells.get(k);
                if (l == null) continue;
                for (int i = 0; i < l.size(); i++)
                    if (l.get(i) == item) {
                        l.remove(i);
                        break;
                    }
                if (l.isEmpty()) cells.remove(k);
            }
        }
        return true;
    }

    public void clear() {
        cells.clear();
        boxes.clear();
    }

    /**
     * Reports every item whose box touches the rectangle (inclusive), each once, in no particular order. Items of the cells
     * the rectangle covers are tested against it exactly, so nothing outside is reported.
     */
    public void query(double qx0, double qz0, double qx1, double qz1, Consumer<T> out) {
        if (boxes.isEmpty() || qx1 < qx0 || qz1 < qz0) return;
        int fx0 = (int) Math.floor(qx0),
                fz0 = (int) Math.floor(qz0),
                fx1 = (int) Math.floor(qx1),
                fz1 = (int) Math.floor(qz1);
        int cx0 = fx0 >> shift, cx1 = fx1 >> shift, cz0 = fz0 >> shift, cz1 = fz1 >> shift;
        long span = (long) (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
        if (span > cells.size()) { // a huge rectangle: walking the filed cells is cheaper than the rectangle's cells
            for (Map.Entry<Long, List<T>> e : cells.entrySet()) {
                int cx = (int) (e.getKey() >> 32), cz = (int) (long) e.getKey();
                if (cx < cx0 || cx > cx1 || cz < cz0 || cz > cz1) continue;
                report(e.getValue(), cx, cz, cx0, cz0, fx0, fz0, fx1, fz1, out);
            }
            return;
        }
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                List<T> l = cells.get(key(cx, cz));
                if (l != null) report(l, cx, cz, cx0, cz0, fx0, fz0, fx1, fz1, out);
            }
        }
    }

    private void report(
            List<T> l, int cx, int cz, int qcx0, int qcz0, int fx0, int fz0, int fx1, int fz1, Consumer<T> out) {
        for (int i = 0, n = l.size(); i < n; i++) {
            T t = l.get(i);
            examined++;
            Box b = boxes.get(t);
            if (b.x1 < fx0 || b.x0 > fx1 || b.z1 < fz0 || b.z0 > fz1) continue;
            // report from the first cell both the item and the query cover (once per item)
            if (cx != Math.max(b.x0 >> shift, qcx0) || cz != Math.max(b.z0 >> shift, qcz0)) continue;
            out.accept(t);
        }
    }

    /**
     * The item nearest to the point (distance to its box, 0 inside it) that {@code accept} lets through, or null: cells are
     * visited in growing rings round the point's cell and the search stops when no farther ring can hold a closer item.
     */
    public T nearest(double x, double z, Predicate<T> accept) {
        if (boxes.isEmpty()) return null;
        int cx = (int) Math.floor(x) >> shift, cz = (int) Math.floor(z) >> shift;
        long cell = 1L << shift;
        T best = null;
        double bd = Double.MAX_VALUE;
        int far = 0;
        for (long k : cells.keySet())
            far = Math.max(far, Math.max(Math.abs((int) (k >> 32) - cx), Math.abs((int) k - cz)));
        for (int r = 0; r <= far; r++) {
            if (best != null && bd <= (double) (r - 1) * cell) break; // nothing in ring r is nearer than (r - 1) cells
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    List<T> l = cells.get(key(cx + dx, cz + dz));
                    if (l == null) continue;
                    for (T t : l) {
                        Box b = boxes.get(t);
                        double ddx = Math.max(Math.max(b.x0 - x, x - b.x1), 0),
                                ddz = Math.max(Math.max(b.z0 - z, z - b.z1), 0);
                        double d = Math.hypot(ddx, ddz);
                        if (d < bd && accept.test(t)) {
                            bd = d;
                            best = t;
                        }
                    }
                }
            }
        }
        return best;
    }

    /** The items touching the rectangle as a new list (for callers that sort them). */
    public List<T> list(double qx0, double qz0, double qx1, double qz1) {
        List<T> out = new ArrayList<>();
        query(qx0, qz0, qx1, qz1, out::add);
        return out;
    }

    /** How many cells hold items (tests). */
    public int cellCount() {
        return cells.size();
    }

    public long examined() {
        return examined;
    }
}
