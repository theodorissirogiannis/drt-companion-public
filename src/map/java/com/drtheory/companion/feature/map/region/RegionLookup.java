package com.drtheory.companion.feature.map.region;

/**
 * "Which sub-region is this block in?" for the readouts (fullscreen map bar, minimap caption), through the priority rule of
 * {@link RegionMerge}: the region-tab samples first (nearest sampled cell within {@code radius} blocks), else what was painted.
 */
public final class RegionLookup {

    /** The value at a block; {@code y} null = the all-heights painted entry only (the surface). */
    public static RegionMerge.Resolved at(String world, int bx, int bz, Integer y, int radius) {
        if (world == null) return RegionMerge.Resolved.NONE;
        return RegionMerge.resolve(
                RegionGrids.get(world).keyAt(bx, bz, radius),
                RegionPaintStore.get(world).lookup(bx >> 4, bz >> 4, y));
    }

    /** The painted label at a block ("Area › Sub-region"), or null when nothing was painted there. */
    public static String paintedLabel(String world, int bx, int by, int bz) {
        if (world == null) return null;
        RegionPaint.Entry e = RegionPaintStore.get(world).lookup(bx >> 4, bz >> 4, by);
        return e == null ? null : e.label();
    }

    private RegionLookup() {}
}
