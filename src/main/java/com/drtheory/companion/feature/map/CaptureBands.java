package com.drtheory.companion.feature.map;

/**
 * Which height bands a clean capture stores. Unlike the live scan (the bands around the player), capture considers every
 * band of the world, but keeps a band only where it can show something the surface does not: the slice's ceiling must lie
 * inside the ground of that column (ceiling y at or below the column's top block), since a slice above the ground just
 * looks down at the surface. {@link CaveScanner} then stores a band for a chunk only when some column has a real floor
 * (a chunk of solid rock, all walls, is skipped). Pure.
 */
public final class CaptureBands {

    /** First and last band of a world of heights {@code minY..maxY}: {lowest, highest}. */
    public static int[] range(int minY, int maxY) {
        return new int[] {MapLayers.bandOf(minY), MapLayers.bandOf(maxY)};
    }

    /** Whether a column whose top block is at {@code topY} is recorded in {@code band}. */
    public static boolean counts(int band, int topY) {
        return MapLayers.bandMaxY(band) <= topY;
    }

    private CaptureBands() {}
}
