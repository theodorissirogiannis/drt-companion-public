package com.drtheory.companion.feature.map.obs.ores.api;

import com.drtheory.companion.core.domain.world.MapLayers;

/**
 * The read-only view of one ore vein: ore blocks of one type that touch, possibly across chunk borders. A vein whose
 * blocks are all gone on a rescan is {@link #mined}. "Mined" only means its exposed blocks were not there on the last
 * scan (mined by someone, or not loaded as before). Times are epoch ms. The observers of the ores feature own and
 * change the data.
 */
public interface OreVein {

    int id();

    /** The ore type, e.g. "iron". */
    String type();

    /** Ore blocks left (0 when mined). */
    int count();

    /** The box over the parts still holding blocks (all parts when mined): {@code {minX, maxX, minY, maxY, minZ, maxZ}}. The cached array: do not change it. */
    int[] box();

    double centerX();

    double centerY();

    double centerZ();

    /** Whether any part had an exposed block within 3 blocks of the surface when last scanned. */
    boolean nearSurface();

    /**
     * Whether the vein shows on that map layer: always on the caves layer; on the surface only when its exposed blocks are within
     * 3 blocks of the surface; on a band when the vein's heights overlap the band's.
     */
    boolean visibleOn(String layer);

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} does. */
    default boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }

    /**
     * As {@link #visibleOn(String, String)}; with {@code deepOnSurface} the Surface layer also shows the veins that lie deeper than
     * 3 blocks under the surface (every other layer is unchanged).
     */
    default boolean visibleOn(String world, String layer, boolean deepOnSurface) {
        return (deepOnSurface && MapLayers.SURFACE.equals(layer)) || visibleOn(world, layer);
    }

    boolean mined();

    /** Ore blocks of this vein broken while the map was watching; 0 for veins saved before it was counted. */
    int minedCount();

    long minedAt();

    long backAt();
}
