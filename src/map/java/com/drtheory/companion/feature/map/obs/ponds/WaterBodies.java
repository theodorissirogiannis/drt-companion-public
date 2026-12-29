package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.feature.map.obs.ores.api.OreExposure;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Connected bodies of water, found by flood fill (6-neighbourhood) through a {@link Grid} (the loaded world). A fish pond is
 * one body: fish in the same body are in the same pond, however long the river. Pure (no Minecraft types).
 * <ul>
 * <li>A fill stops at {@value #MAX_BLOCKS} blocks or when the body spans more than {@value #MAX_SPAN} blocks on an axis, and
 *     fails when it reaches a column in a chunk that is not loaded: such a result is {@code null} (the caller falls back to
 *     distance), never a half body.</li>
 * <li>Complete bodies are cached with their cells, so the fish of a body cost one set lookup, not a fill. A failed start is
 *     not retried for {@value #RETRY_MS} ms.</li>
 * </ul>
 */
public final class WaterBodies {

    public static final int MAX_BLOCKS = 20_000, MAX_SPAN = 160, MAX_CACHED = 32;
    public static final long RETRY_MS = 30_000L;

    /** The world as the fill sees it. */
    public interface Grid {
        /** Water in the block: source, flowing or waterlogged. */
        boolean water(int x, int y, int z);

        /** Whether the chunk of the column is loaded (an unloaded column ends the fill unsuccessfully). */
        boolean loaded(int x, int z);
    }

    /** What the pond logic asks: the body that holds a point, or null when unknown (not water, not loaded, too big). */
    public interface Lookup {
        Body bodyOf(double x, double y, double z);
    }

    /** One complete water body: id (unique per body, per session), bounds (blocks, inclusive) and cells. */
    public static final class Body {
        public final long id;
        public int minX = Integer.MAX_VALUE,
                maxX = Integer.MIN_VALUE,
                minY = Integer.MAX_VALUE,
                maxY = Integer.MIN_VALUE,
                minZ = Integer.MAX_VALUE,
                maxZ = Integer.MIN_VALUE;
        final Set<Long> cells = new HashSet<>();

        Body(long id) {
            this.id = id;
        }

        public boolean contains(int x, int y, int z) {
            return cells.contains(OreExposure.pack(x, y, z));
        }

        /** Whether the block or one right above / below it is part of the body (a fish's block may be a hair off). */
        public boolean containsNear(double x, double y, double z) {
            int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
            return contains(bx, by, bz) || contains(bx, by - 1, bz) || contains(bx, by + 1, bz);
        }

        public int size() {
            return cells.size();
        }
    }

    private final Grid grid;
    private final List<Body> cache = new ArrayList<>();
    private final Map<Long, Long> failedAt = new HashMap<>();
    private long nextId = 1;

    /** The clock the per-call time budget reads; tests pass a frozen one so fills advance by {@link #STEP} blocks regardless of machine speed. */
    private final LongSupplier nanos;

    public WaterBodies(Grid grid) {
        this(grid, System::nanoTime);
    }

    WaterBodies(Grid grid, LongSupplier nanos) {
        this.grid = grid;
        this.nanos = nanos;
    }

    /** Blocks one fill may expand per call: a big lake is filled over several polls instead of in one frame. */
    public static final int STEP = 4000;
    /** Time one fill call may take on the client thread (checked every 256 blocks). */
    public static final long BUDGET_NANOS = 3_000_000L;
    /** A fill nobody has asked about for this long is dropped. */
    public static final long STALE_MS = 10_000L;

    /** A fill in progress: the body so far and its frontier. */
    private static final class Fill {
        final Body body;
        final ArrayDeque<int[]> queue = new ArrayDeque<>();
        long lastAsked, startKey, advancedAt = Long.MIN_VALUE;

        Fill(Body body) {
            this.body = body;
        }
    }

    private Fill pending;

    /**
     * The complete body that holds the point (a cached one, else a fill from it), or null. A fill advances by at most
     * {@value #STEP} blocks per call and gives null until it is complete, so the caller's distance rule applies meanwhile; one fill
     * runs at a time (the others wait for it). {@code now} in ms.
     */
    public Body bodyOf(double x, double y, double z, long now) {
        for (Body b : cache) if (b.containsNear(x, y, z)) return b;
        if (pending != null && now - pending.lastAsked > STALE_MS) pending = null;
        if (pending != null) {
            if (!pending.body.containsNear(x, y, z)) return null; // another fill is running
            pending.lastAsked = now;
            if (pending.advancedAt == now)
                return null; // every fish of one poll asks: the fill advances once per poll, not once per fish
            return advance(now);
        }
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        int sy = grid.water(bx, by, bz)
                ? by
                : grid.water(bx, by - 1, bz) ? by - 1 : grid.water(bx, by + 1, bz) ? by + 1 : Integer.MIN_VALUE;
        if (sy == Integer.MIN_VALUE) return null;
        long key = OreExposure.pack(bx, sy, bz);
        Long failed = failedAt.get(key);
        if (failed != null && now - failed < RETRY_MS) return null;
        Body b = new Body(nextId++);
        pending = new Fill(b);
        pending.lastAsked = now;
        pending.startKey = key;
        b.cells.add(key);
        pending.queue.add(new int[] {bx, sy, bz});
        return advance(now);
    }

    /** Whether a fill is running (tests, perf). */
    public boolean filling() {
        return pending != null;
    }

    private Body advance(long now) {
        Fill f = pending;
        Body b = f.body;
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        f.advancedAt = now;
        int steps = 0;
        long deadline = nanos.getAsLong() + BUDGET_NANOS;
        while (!f.queue.isEmpty() && steps++ < STEP) {
            if ((steps & 255) == 0 && nanos.getAsLong() > deadline)
                break; // a slow frame: the rest waits for the next poll
            int[] p = f.queue.poll();
            b.minX = Math.min(b.minX, p[0]);
            b.maxX = Math.max(b.maxX, p[0]);
            b.minY = Math.min(b.minY, p[1]);
            b.maxY = Math.max(b.maxY, p[1]);
            b.minZ = Math.min(b.minZ, p[2]);
            b.maxZ = Math.max(b.maxZ, p[2]);
            if (b.cells.size() > MAX_BLOCKS
                    || b.maxX - b.minX >= MAX_SPAN
                    || b.maxY - b.minY >= MAX_SPAN
                    || b.maxZ - b.minZ >= MAX_SPAN) return fail(f, now);
            for (int[] o : d) {
                int x = p[0] + o[0], y = p[1] + o[1], z = p[2] + o[2];
                long k = OreExposure.pack(x, y, z);
                if (b.cells.contains(k)) continue;
                if (!grid.loaded(x, z)) return fail(f, now);
                if (!grid.water(x, y, z)) continue;
                b.cells.add(k);
                f.queue.add(new int[] {x, y, z});
            }
        }
        if (!f.queue.isEmpty()) return null; // continues at the next call
        pending = null;
        if (cache.size() >= MAX_CACHED) cache.remove(0);
        cache.add(b);
        return b;
    }

    private Body fail(Fill f, long now) {
        pending = null;
        if (failedAt.size() > 1024) failedAt.clear();
        failedAt.put(f.startKey, now);
        return null;
    }
}
