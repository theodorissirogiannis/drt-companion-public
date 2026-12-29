package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.SpatialIndex;
import com.drtheory.companion.feature.map.VersionedIndex;
import com.drtheory.companion.feature.map.ViewRect;
import com.drtheory.companion.feature.map.markers.Marker;
import com.drtheory.companion.feature.map.markers.MarkerStore;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreVein;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import com.drtheory.companion.feature.map.obs.ponds.api.PondLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;

/**
 * The spatial indexes the map overlays and the minimap query with the visible rectangle (see {@link SpatialIndex}): one per
 * kind of observation, per world, rebuilt lazily when the owning set's version moves ({@link VersionedIndex}). Everything
 * here is main-thread only (the overlays draw there).
 */
public final class MapIndexes {

    private static final VersionedIndex<Chest> CHESTS = new VersionedIndex<>((c, b) -> {
        b[0] = c.x;
        b[1] = c.z;
        b[2] = c.x;
        b[3] = c.z;
    });
    private static final VersionedIndex<OreVein> VEINS = new VersionedIndex<>((v, b) -> {
        int[] bx = v.box();
        b[0] = bx[0];
        b[1] = bx[4];
        b[2] = bx[1];
        b[3] = bx[5];
    });
    private static final VersionedIndex<Pond> PONDS = new VersionedIndex<>((p, b) -> {
        b[0] = (int) Math.floor(p.markerX());
        b[1] = (int) Math.floor(p.markerZ());
        b[2] = b[0];
        b[3] = b[1]; // an icon at the marker, not the (lake-sized) area
    });
    private static final VersionedIndex<SpawnArea> AREAS = new VersionedIndex<>((a, b) -> {
        b[0] = (int) Math.floor(a.minX());
        b[1] = (int) Math.floor(a.minZ());
        b[2] = (int) Math.floor(a.maxX());
        b[3] = (int) Math.floor(a.maxZ());
    });
    private static final VersionedIndex<Marker> MARKERS = new VersionedIndex<>((m, b) -> {
        b[0] = (int) Math.floor(m.x());
        b[1] = (int) Math.floor(m.z());
        b[2] = b[0];
        b[3] = b[1];
    });
    private static Object markerSet;
    private static long markerStamp;

    public static SpatialIndex<Chest> chests(String world) {
        return CHESTS.get(world, ChestLayer.version(world), () -> ChestLayer.chests(world));
    }

    public static SpatialIndex<OreVein> veins(String world) {
        return VEINS.get(world, OreLayer.version(world), () -> OreLayer.veins(world));
    }

    public static SpatialIndex<Pond> ponds(String world) {
        return PONDS.get(world, PondLayer.version(world), () -> PondLayer.ponds(world));
    }

    public static SpatialIndex<SpawnArea> areas(String world) {
        return AREAS.get(world, SpawnLayer.version(world), () -> SpawnLayer.areas(world));
    }

    /** The website / wiki markers of a world (static data: the index is rebuilt when the store hands out another set). */
    static SpatialIndex<Marker> markers(String world) {
        Object set = MarkerStore.get();
        if (set != markerSet) {
            markerSet = set;
            markerStamp++;
            MARKERS.clear();
        }
        return MARKERS.get(world, markerStamp, () -> MarkerStore.get().of(world));
    }

    /** The world rectangle {@code {minX, minZ, maxX, maxZ}} the view shows, grown by {@code padPx} screen pixels. */
    public static double[] rect(MapOverlayView v, double padPx) {
        return ViewRect.of(
                v.worldX(v.left()),
                v.worldZ(v.top()),
                v.worldX(v.left() + v.width()),
                v.worldZ(v.top() + v.height()),
                ViewRect.blocks(padPx, v.zoom()));
    }

    private MapIndexes() {}
}
