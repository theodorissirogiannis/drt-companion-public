package com.drtheory.companion.feature.map;

/** The world rectangle a screen viewport shows, pure: what the overlays hand to {@link SpatialIndex#query}. */
public final class ViewRect {

    /**
     * {@code {minX, minZ, maxX, maxZ}} of the world area between two corner points (in any order), grown by {@code pad}
     * blocks on every side (the size of an icon or label in blocks, so one that sticks into the view is found).
     */
    public static double[] of(double ax, double az, double bx, double bz, double pad) {
        return new double[] {
            Math.min(ax, bx) - pad, Math.min(az, bz) - pad, Math.max(ax, bx) + pad, Math.max(az, bz) + pad
        };
    }

    /** Blocks that {@code px} screen pixels cover at {@code zoom} pixels per block (zoom floored so a tiny zoom stays finite). */
    public static double blocks(double px, double zoom) {
        return px / Math.max(zoom, 0.01);
    }

    private ViewRect() {}
}
