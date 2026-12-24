package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One {@link SpatialIndex} per map world, rebuilt lazily: {@link #get} returns the cached index while the world's set
 * version (a counter its set bumps on every change) is the one it was built at, else files the items again. Reading the
 * version is O(1); a rebuild is one pass over the items (a few hundred to a few thousand, only after a change).
 * Pure (no Minecraft types); the overlays keep one per kind of item.
 */
public final class VersionedIndex<T> {

    /** The box of an item in block coordinates, inclusive: {minX, minZ, maxX, maxZ}. */
    @FunctionalInterface
    public interface Bounds<T> {
        void of(T item, int[] out);
    }

    private record Entry<T>(long version, SpatialIndex<T> index) {}

    private final Map<String, Entry<T>> byWorld = new HashMap<>();
    private final Bounds<T> bounds;
    private final int shift;
    private final int[] box = new int[4];
    /** How many rebuilds happened (tests, perf). */
    int rebuilds;

    public VersionedIndex(Bounds<T> bounds) {
        this(bounds, SpatialIndex.DEFAULT_SHIFT);
    }

    public VersionedIndex(Bounds<T> bounds, int shift) {
        this.bounds = bounds;
        this.shift = shift;
    }

    /**
     * The index of {@code world} for the data at {@code version}; {@code items} is only called to (re)build.
     */
    public SpatialIndex<T> get(String world, long version, Supplier<? extends Collection<T>> items) {
        Entry<T> e = byWorld.get(world);
        if (e != null && e.version == version) return e.index;
        long perfT = Perf.start();
        Collection<T> all = items.get();
        SpatialIndex<T> idx = new SpatialIndex<>(shift);
        for (T t : all) {
            bounds.of(t, box);
            idx.add(t, box[0], box[1], box[2], box[3]);
        }
        byWorld.put(world, new Entry<>(version, idx));
        rebuilds++;
        Perf.end(MapPerfKeys.INDEX_BUILD, perfT);
        return idx;
    }

    public void clear() {
        byWorld.clear();
    }
}
