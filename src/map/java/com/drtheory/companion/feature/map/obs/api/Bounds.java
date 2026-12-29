package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;

/**
 * An axis-aligned box of an observation ({@link Pond}, {@link SpawnArea}) and the one set of box rules they share: growing to hold a point,
 * horizontal and vertical gaps, centres, and which map layer shows a span of heights. Immutable; the observations keep their six public
 * fields and build a {@code Bounds} from them to ask.
 */
public record Bounds(double minX, double maxX, double minY, double maxY, double minZ, double maxZ) {

    /** The box that holds just the point. */
    public static Bounds at(double x, double y, double z) {
        return new Bounds(x, x, y, y, z, z);
    }

    /** This box grown to hold the point; this same box when it already did. */
    public Bounds extend(double x, double y, double z) {
        if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) return this;
        return new Bounds(
                Math.min(minX, x),
                Math.max(maxX, x),
                Math.min(minY, y),
                Math.max(maxY, y),
                Math.min(minZ, z),
                Math.max(maxZ, z));
    }

    public double centerX() {
        return (minX + maxX) / 2;
    }

    public double centerY() {
        return (minY + maxY) / 2;
    }

    public double centerZ() {
        return (minZ + maxZ) / 2;
    }

    /** Horizontal distance from the point to the box (0 inside). */
    public double distance(double x, double z) {
        return Math.hypot(Math.max(Math.max(minX - x, x - maxX), 0), Math.max(Math.max(minZ - z, z - maxZ), 0));
    }

    /** Horizontal gap between the two boxes (0 when they overlap). */
    public double gap(Bounds o) {
        return Math.hypot(
                Math.max(Math.max(o.minX - maxX, minX - o.maxX), 0),
                Math.max(Math.max(o.minZ - maxZ, minZ - o.maxZ), 0));
    }

    /** Vertical gap between the box's heights and a height (0 inside). */
    public double vGap(double y) {
        return Math.max(Math.max(minY - y, y - maxY), 0);
    }

    /** Vertical gap between the two boxes (0 when they overlap). */
    public double vGap(Bounds o) {
        return Math.max(Math.max(o.minY - maxY, minY - o.maxY), 0);
    }

    /** Whether the box is drawn on that map layer: see {@link #showsHeights}. */
    public boolean visibleOn(String layer) {
        return showsHeights(layer, minY, maxY);
    }

    /**
     * Whether something spanning the heights {@code minY} to {@code maxY} is drawn on that map layer: always on the surface, on a band that
     * holds some of those heights (a block's top face is at {@code y + 1}), never on caves.
     */
    public static boolean showsHeights(String layer, double minY, double maxY) {
        if (MapLayers.SURFACE.equals(layer)) return true;
        Integer b = MapLayers.bandNumber(layer);
        return b != null && MapLayers.bandMinY(b) <= maxY + 1 && MapLayers.bandMaxY(b) + 1 >= minY;
    }
}
