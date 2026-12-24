package com.drtheory.companion.feature.map.atlas;

import java.util.Objects;

/**
 * One outline of the merged region data: a region, or one polygon of a sub-region (a split sub-region has several items with the same
 * name; only the {@code primary} one is labelled and searched). {@code regionOnly} marks a leftover outline that carries the region's name
 * and no sub-region of its own. {@code x, z} is the label point. {@code px / pz} are the polygon's world points. {@code tiers} is the
 * density string ("2:Low,2:Mid", "3:" for a tier without a density), {@code tier} its highest tier (0 when none), {@code alignment} the
 * webapp's word (Lawful / Wilderness / Chaotic / Warzone) or null. {@code landmark} marks a named place DR's HUD does not show as a
 * sub-region (baked from the development view's Landmark kind): drawn dashed, not filled. {@code mapLayer} is where it lies ("Surface", "Caves", "Surface and Cave"; information only, null when not
 * known). {@code world} is the map world the item was baked for (null in older data: decided by position, {@link AtlasData#worldOf}). Bounds and area are computed once. Immutable by use.
 */
public record AtlasItem(
        AtlasLayer layer,
        String name,
        String region,
        double x,
        double z,
        int tier,
        String alignment,
        String tiers,
        String outpostSize,
        double[] banner,
        double[] px,
        double[] pz,
        double minX,
        double minZ,
        double maxX,
        double maxZ,
        double area,
        boolean primary,
        boolean regionOnly,
        boolean landmark,
        String mapLayer,
        String world) {

    /** Whether the item has an outline to draw and hit-test. */
    public boolean hasShape() {
        return px.length >= 3;
    }

    /** The layer's colour (a sub-region's own comes from {@link SubRegions#colour}). */
    public int colour() {
        return layer.rgb;
    }

    /**
     * Whether the other item is a part of the same sub-region (same name and region): a split sub-region lights up as one on hover. Never
     * true for region-only areas (a region has several, each its own) or for different layers.
     */
    public boolean sameShape(AtlasItem o) {
        return o == this
                || o != null
                        && !regionOnly
                        && !o.regionOnly
                        && layer == o.layer
                        && name.equals(o.name)
                        && Objects.equals(region, o.region);
    }

    public boolean intersects(double x0, double z0, double x1, double z1) {
        return maxX >= x0 && minX <= x1 && maxZ >= z0 && minZ <= z1;
    }
}
