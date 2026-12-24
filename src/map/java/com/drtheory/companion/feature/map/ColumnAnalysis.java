package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapLayers;

/**
 * Looks down one block column for the underground layers. Pure: the column is read through {@link Column}, so the
 * scanner feeds it a chunk and the tests a few arrays. Nothing here depends on light.
 * <ul>
 * <li><b>Band n</b> (y from 16n to 16n + 15) is the view straight down from the band's ceiling, y = 16n + 15. A solid
 *     ceiling block is a {@link #WALL} (a ceiling above the column's top is open sky: you see the top of the column). Otherwise go down through any depth of air to the first solid or fluid block:
 *     that is the floor ({@code bandFloor}); fluids stop the search at their surface. No limit but the world bottom;
 *     nothing found = {@link #NONE}. The scanner shades the floor by {@code ceiling - floor}.</li>
 * <li><b>Cave</b>: from the top of the column pass the first solid run (the roof: the topmost solid block and the solid
 *     blocks right under it), then the first air below it, then the first non-air block below that air is the cave
 *     floor. A column open to the sky all the way down has its ground as the roof, so open fields show the first cave
 *     under them. The air only counts as a cave when the roof is at least {@value #THICK_ROOF} blocks thick or at least
 *     half of its blocks are natural ({@link NaturalBlocks}): a 1-2 block plank roof over a room is a house, so the
 *     search goes on below it, with the floor of that gap as the top of the next roof. No cave = {@link #NONE}.
 *     {@link Result#caveDepth} is the roof's underside minus the floor.</li>
 * </ul>
 * Fluids are neither air nor solid. Leaves count as air (the scanner decides), so forests aren't caves.
 */
public final class ColumnAnalysis {

    public static final int NONE = Integer.MIN_VALUE;
    /** A band whose ceiling block is solid: drawn as flat rock. */
    public static final int WALL = Integer.MIN_VALUE + 1;

    public static final int AIR = 0, SOLID = 1, FLUID = 2;
    /** A roof this thick (blocks) makes a cave whatever it is built of. */
    public static final int THICK_ROOF = 4;

    /** Read access to one column. Heights are world Y. */
    public interface Column {
        /** {@link #AIR} (air and walk-through blocks), {@link #SOLID} or {@link #FLUID}. Above the column's top: AIR. */
        int kind(int y);

        /** {@link #AIR} / {@link #SOLID} when the whole 16-block section holding y is that kind (lets searches jump over it), else -1. */
        default int uniform(int y) {
            return -1;
        }

        /** Whether the solid block at y is natural terrain ({@link NaturalBlocks}); callers without block types say yes. */
        default boolean natural(int y) {
            return true;
        }
    }

    /** Output; reuse one per column. {@code bandFloor[i]} is the floor of band {@code minBand + i}. */
    public static final class Result {
        public int caveFloor = NONE, caveDepth;
        public final int[] bandFloor;

        public Result(int bandCount) {
            bandFloor = new int[bandCount];
        }
    }

    /**
     * @param col     the column
     * @param minY    lowest block height of the world
     * @param topY    highest height that may be non-air (everything above is air)
     * @param minBand first band to compute; {@code out.bandFloor.length} bands from there
     * @param withCave whether to search the cave floor
     */
    public static void analyse(Column col, int minY, int topY, int minBand, boolean withCave, Result out) {
        out.caveFloor = NONE;
        out.caveDepth = 0;
        if (withCave) cave(col, minY, topY, out);
        bands(col, minY, topY, minBand, out);
    }

    /** First y at or below {@code from} whose kind is {@code kind}; {@code minY - 1} = none. */
    private static int findKind(Column col, int from, int minY, int kind) {
        for (int y = from; y >= minY; y--) {
            int u = col.uniform(y);
            if (u == kind) return y;
            if (u >= 0) {
                y = Math.floorDiv(y, 16) * 16;
                continue;
            } // another uniform kind: next section
            if (col.kind(y) == kind) return y;
        }
        return minY - 1;
    }

    /** First y at or below {@code from} whose kind is not {@code kind}; {@code minY - 1} = none. */
    private static int findNot(Column col, int from, int minY, int kind) {
        for (int y = from; y >= minY; y--) {
            int u = col.uniform(y);
            if (u >= 0 && u != kind) return y;
            if (u == kind) {
                y = Math.floorDiv(y, 16) * 16;
                continue;
            }
            if (col.kind(y) != kind) return y;
        }
        return minY - 1;
    }

    private static void cave(Column col, int minY, int topY, Result out) {
        int from = topY;
        while (true) {
            int top = findKind(col, from, minY, SOLID); // topmost solid block: the roof's top
            if (top < minY) return;
            int under = findNot(col, top, minY, SOLID); // first block below the solid run
            if (under < minY) return;
            int air = findKind(col, under, minY, AIR); // first air below it
            if (air < minY) return;
            int floor = findNot(col, air, minY, AIR); // first non-air below that air
            if (floor < minY) return;
            if (roofMakesCave(col, top, under)) {
                out.caveFloor = floor;
                out.caveDepth = under + 1 - floor;
                return;
            }
            from = floor; // a built roof over a room: look for the next roof + gap further down
        }
    }

    /** Roof = solid blocks under+1 .. top: thick enough, or at least half of it natural. */
    private static boolean roofMakesCave(Column col, int top, int under) {
        int thick = top - under;
        if (thick >= THICK_ROOF) return true;
        int natural = 0;
        for (int y = under + 1; y <= top; y++) if (col.natural(y)) natural++;
        return natural * 2 >= thick;
    }

    private static void bands(Column col, int minY, int topY, int minBand, Result out) {
        // Highest band first: a ceiling that lies in the air just scanned through shares its floor.
        int scannedFrom = Integer.MIN_VALUE, scannedFloor = minY - 1;
        for (int i = out.bandFloor.length - 1; i >= 0; i--) {
            int ceil = MapLayers.bandMaxY(minBand + i);
            int s = Math.min(ceil, topY);
            if (s < minY) {
                out.bandFloor[i] = NONE;
                continue;
            }
            if (scannedFrom != Integer.MIN_VALUE && s <= scannedFrom && s > scannedFloor) {
                out.bandFloor[i] = scannedFloor < minY ? NONE : scannedFloor;
                continue;
            }
            if (ceil <= topY && col.kind(ceil) == SOLID) {
                out.bandFloor[i] = WALL;
                scannedFrom = Integer.MIN_VALUE;
                continue;
            }
            int f = findNot(col, s, minY, AIR);
            scannedFrom = s;
            scannedFloor = f;
            out.bandFloor[i] = f < minY ? NONE : f;
        }
    }

    private ColumnAnalysis() {}
}
