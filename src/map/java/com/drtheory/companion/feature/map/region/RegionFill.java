package com.drtheory.companion.feature.map.region;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

/** Chunk geometry of the paint tool: the flood fill, brush squares and the line between two mouse positions. Pure. */
public final class RegionFill {

    public static final int CAP = 4096;

    /** {@code chunks} is empty unless {@code ok}; {@code reason} says why not (for the chat line). */
    public record Result(Set<Long> chunks, boolean ok, String reason) {}

    /**
     * Flood fill from {@code start} through chunks that are not {@code assigned} (painted or sampled), 4-connected. The area
     * must be enclosed: when it grows past {@code cap} chunks the fill is refused (nothing is returned), so a leaky outline
     * never paints half a continent.
     */
    public static Result flood(long start, int cap, LongPredicate assigned) {
        if (assigned.test(start)) return new Result(Set.of(), false, "that chunk already has a region");
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Long> q = new ArrayDeque<>();
        seen.add(start);
        q.add(start);
        while (!q.isEmpty()) {
            long p = q.poll();
            int x = RegionPaint.cx(p), z = RegionPaint.cz(p);
            long[] ns = {
                RegionPaint.pack(x + 1, z),
                RegionPaint.pack(x - 1, z),
                RegionPaint.pack(x, z + 1),
                RegionPaint.pack(x, z - 1)
            };
            for (long n : ns) {
                if (seen.contains(n) || assigned.test(n)) continue;
                if (seen.size() >= cap)
                    return new Result(Set.of(), false, "not enclosed (more than " + cap + " chunks)");
                seen.add(n);
                q.add(n);
            }
        }
        return new Result(seen, true, "");
    }

    /** The chunks under a square brush of odd {@code size} (1, 3, 5) centred on a chunk. */
    public static List<Long> brush(int cx, int cz, int size) {
        int r = Math.max(0, (size - 1) / 2);
        List<Long> out = new ArrayList<>();
        for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) out.add(RegionPaint.pack(cx + dx, cz + dz));
        return out;
    }

    /** Chunks on the line from one chunk to another, both included (Bresenham), so a fast drag leaves no gaps. */
    public static List<Long> line(int x0, int z0, int x1, int z1) {
        List<Long> out = new ArrayList<>();
        int dx = Math.abs(x1 - x0), dz = Math.abs(z1 - z0), sx = x0 < x1 ? 1 : -1, sz = z0 < z1 ? 1 : -1, err = dx - dz;
        int x = x0, z = z0;
        while (true) {
            out.add(RegionPaint.pack(x, z));
            if (x == x1 && z == z1) break;
            int e2 = 2 * err;
            if (e2 > -dz) {
                err -= dz;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                z += sz;
            }
        }
        return out;
    }

    private RegionFill() {}
}
