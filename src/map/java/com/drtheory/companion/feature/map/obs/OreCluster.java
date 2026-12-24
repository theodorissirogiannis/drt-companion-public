package com.drtheory.companion.feature.map.obs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The ore blocks of one type inside one chunk that are at most {@value #MERGE_DISTANCE} blocks apart (Chebyshev distance): one part of a vein. A vein that
 * crosses a chunk border is made of one cluster per chunk ({@link OreSet} joins them). Pure (no Minecraft types).
 * <p>
 * Besides the count and the bounding box a cluster keeps its blocks on the chunk's border columns ({@link #edge}, capped
 * at {@value #MAX_EDGE}), which is all the neighbour chunk needs to tell whether the vein goes on over there. A cluster
 * whose blocks are gone is {@link #gone} (count 0, box kept so a vein back at the same place is recognised).
 */
public final class OreCluster {

    public static final int MAX_EDGE = 256;

    String type;
    int cx, cz;
    int count;
    int minX, maxX, minY, maxY, minZ, maxZ;
    /** At least one (exposed) block lies within 3 blocks of the surface (see {@link OreBlock#nearSurface}). */
    boolean nearSurface;

    boolean gone;
    /** Packed positions ({@link #pack}) of the blocks in the chunk's outermost columns. */
    long[] edge = new long[0];
    /** The vein this cluster belongs to (set by {@link OreSet}; not saved here). */
    OreVein vein;

    /** A copy for another thread (the {@code edge} array is replaced, never changed, so it is shared; the vein link is not copied). */
    OreCluster copy() {
        OreCluster c = new OreCluster();
        c.type = type;
        c.cx = cx;
        c.cz = cz;
        c.count = count;
        c.minX = minX;
        c.maxX = maxX;
        c.minY = minY;
        c.maxY = maxY;
        c.minZ = minZ;
        c.maxZ = maxZ;
        c.nearSurface = nearSurface;
        c.gone = gone;
        c.edge = edge;
        return c;
    }

    /** One exposed ore block found while scanning ({@link OreExposure}): world position, type, and whether it lies within 3 blocks of the surface. */
    public record OreBlock(int x, int y, int z, String type, boolean nearSurface) {}

    /** Whether the two boxes, each grown by one block, overlap (cheap "same place" test between scans). */
    boolean overlaps(OreCluster o) {
        return minX - 1 <= o.maxX
                && maxX + 1 >= o.minX
                && minY - 1 <= o.maxY
                && maxY + 1 >= o.minY
                && minZ - 1 <= o.maxZ
                && maxZ + 1 >= o.minZ;
    }

    /** Same-type ore blocks at most this far apart (Chebyshev distance) are one vein, transitively. */
    public static final int MERGE_DISTANCE = 16;
    /** Empty blocks that may lie between two boxes of one vein ({@code MERGE_DISTANCE - 1}). */
    public static final int GAP = MERGE_DISTANCE - 1;

    /** Empty blocks between the two boxes along the axis where they are farthest apart (0 when they touch or overlap). */
    int gap(OreCluster o) {
        int dx = Math.max(Math.max(o.minX - maxX - 1, minX - o.maxX - 1), 0);
        int dy = Math.max(Math.max(o.minY - maxY - 1, minY - o.maxY - 1), 0);
        int dz = Math.max(Math.max(o.minZ - maxZ - 1, minZ - o.maxZ - 1), 0);
        return Math.max(dx, Math.max(dy, dz));
    }

    /** Whether the two parts are one vein: same type, both holding blocks, boxes with at most {@value #GAP} empty blocks between them. */
    boolean touches(OreCluster o) {
        return !gone && !o.gone && type.equals(o.type) && gap(o) <= GAP;
    }

    public double centerX() {
        return (minX + maxX + 1) / 2.0;
    }

    public double centerY() {
        return (minY + maxY + 1) / 2.0;
    }

    public double centerZ() {
        return (minZ + maxZ + 1) / 2.0;
    }

    // ------------------------------------------------------------------ flood fill

    /**
     * Groups the ore blocks of one chunk into clusters: blocks of the same type within Chebyshev distance {@value #MERGE_DISTANCE} (transitively) are one
     * cluster. Flood fill from each unvisited block through a hash of the hits, so the cost follows the number of ore
     * blocks, not the chunk's volume. Order: by first block in the input.
     */
    public static List<OreCluster> find(int cx, int cz, List<OreBlock> blocks) {
        Map<Long, List<Integer>> at =
                new HashMap<>(); // buckets of MERGE_DISTANCE blocks: a block within that distance is in the 27 buckets
        // around
        for (int i = 0; i < blocks.size(); i++) {
            OreBlock b = blocks.get(i);
            at.computeIfAbsent(
                            pack(
                                    Math.floorDiv(b.x(), MERGE_DISTANCE),
                                    Math.floorDiv(b.y(), MERGE_DISTANCE),
                                    Math.floorDiv(b.z(), MERGE_DISTANCE)),
                            k -> new ArrayList<>())
                    .add(i);
        }
        boolean[] seen = new boolean[blocks.size()];
        List<OreCluster> out = new ArrayList<>();
        int[] stack = new int[blocks.size()];
        for (int start = 0; start < blocks.size(); start++) {
            if (seen[start]) continue;
            OreBlock first = blocks.get(start);
            OreCluster c = new OreCluster();
            c.type = first.type();
            c.cx = cx;
            c.cz = cz;
            c.minX = c.minY = c.minZ = Integer.MAX_VALUE;
            c.maxX = c.maxY = c.maxZ = Integer.MIN_VALUE;
            List<Long> edge = new ArrayList<>();
            int sp = 0;
            stack[sp++] = start;
            seen[start] = true;
            while (sp > 0) {
                OreBlock b = blocks.get(stack[--sp]);
                c.count++;
                c.minX = Math.min(c.minX, b.x());
                c.maxX = Math.max(c.maxX, b.x());
                c.minY = Math.min(c.minY, b.y());
                c.maxY = Math.max(c.maxY, b.y());
                c.minZ = Math.min(c.minZ, b.z());
                c.maxZ = Math.max(c.maxZ, b.z());
                c.nearSurface |= b.nearSurface();
                int lx = b.x() & 15, lz = b.z() & 15;
                if ((lx == 0 || lx == 15 || lz == 0 || lz == 15) && edge.size() < MAX_EDGE)
                    edge.add(pack(b.x(), b.y(), b.z()));
                for (int dx = -1; dx <= 1; dx++)
                    for (int dy = -1; dy <= 1; dy++)
                        for (int dz = -1; dz <= 1; dz++) {
                            List<Integer> near = at.get(pack(
                                    Math.floorDiv(b.x(), MERGE_DISTANCE) + dx,
                                    Math.floorDiv(b.y(), MERGE_DISTANCE) + dy,
                                    Math.floorDiv(b.z(), MERGE_DISTANCE) + dz));
                            if (near == null) continue;
                            for (int j : near) {
                                OreBlock o = blocks.get(j);
                                if (seen[j] || !o.type().equals(c.type)) continue;
                                if (Math.max(
                                                Math.abs(o.x() - b.x()),
                                                Math.max(Math.abs(o.y() - b.y()), Math.abs(o.z() - b.z())))
                                        > MERGE_DISTANCE) continue;
                                seen[j] = true;
                                stack[sp++] = j;
                            }
                        }
            }
            c.edge = new long[edge.size()];
            for (int i = 0; i < c.edge.length; i++) c.edge[i] = edge.get(i);
            out.add(c);
        }
        return out;
    }

    // ------------------------------------------------------------------ packed block positions

    /** x and z in 26 bits each, y + 2048 in 12 (the world is far inside those ranges). */
    public static long pack(int x, int y, int z) {
        return ((x & 0x3FFFFFFL) << 38) | ((z & 0x3FFFFFFL) << 12) | ((y + 2048) & 0xFFFL);
    }

    public static int unpackX(long p) {
        return (int) (p >> 38);
    }

    public static int unpackZ(long p) {
        return (int) ((p << 26) >> 38);
    }

    public static int unpackY(long p) {
        return (int) (p & 0xFFFL) - 2048;
    }
}
