package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.domain.world.NamedPlace;
import com.drtheory.companion.platform.map.PlaceNames;
import org.jspecify.annotations.Nullable;

/**
 * The map's answer to {@link PlaceNames}: the region the point lies in and the sub-region that holds it, else the sub-region whose
 * label point is nearest within {@value #NEAR} blocks. The death messages and the party frame both ask this one rule. Pure over an {@link AtlasData}.
 */
public final class MapPlaceNames {

    /** How far from a point the nearest sub-region's label may be when no sub-region outline holds the point, in blocks. */
    public static final double NEAR = 120;

    private MapPlaceNames() {}

    /** The names of (x, z) in a map world, or null when the atlas names neither a region nor a place there. */
    public static @Nullable NamedPlace find(@Nullable AtlasData atlas, @Nullable String world, double x, double z) {
        if (atlas == null || world == null) return null;
        String region = atlas.regionAt(world, x, z);
        AtlasItem place = atlas.namedAt(world, x, z, false);
        boolean outpost = place != null && place.outpostSize() != null; // only a sub-region that holds the point
        if (place == null) place = nearest(atlas, world, x, z);
        if (region == null && place != null) region = place.region();
        if (region == null && place == null) return null;
        String r = blank(region), p = place == null ? null : blank(place.name());
        return r == null && p == null ? null : new NamedPlace(r, p, outpost);
    }

    private static @Nullable AtlasItem nearest(AtlasData atlas, String world, double x, double z) {
        AtlasItem best = null;
        double bestSq = NEAR * NEAR;
        for (AtlasItem it : atlas.items(world, AtlasLayer.NAMED)) {
            if (it.regionOnly()) continue;
            double dx = it.x() - x, dz = it.z() - z, d = dx * dx + dz * dz;
            if (d <= bestSq) {
                bestSq = d;
                best = it;
            }
        }
        return best;
    }

    private static @Nullable String blank(@Nullable String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
