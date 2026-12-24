package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.domain.world.MapLayers;
import java.util.ArrayList;
import java.util.List;

/**
 * One ore vein: ore blocks of one type that touch, possibly across chunk borders (one {@link OreCluster} per chunk).
 * Totals are derived from the parts. A vein whose blocks are all gone on a rescan is {@link #mined} (with the time);
 * when exposed blocks of it show up again it is not mined any more and {@link #backAt} says when the scan saw it again.
 * "Mined" only means its exposed blocks were not there on the last scan (mined by someone, or not loaded as before);
 * DR's "ORE RESPAWNED" chat line is a mining enchant proc and has nothing to do with it. Times are epoch ms. Pure (no Minecraft
 * types).
 */
public final class OreVein {

    public int id;
    public String type;
    final List<OreCluster> parts = new ArrayList<>();
    long firstSeen, lastSeen, minedAt, backAt;
    boolean mined;
    /** Ore blocks of this vein broken while the map was watching (a block change from the ore to something else near the vein); 0 for veins saved before it was counted. */
    int minedCount;

    public OreVein(int id, String type) {
        this.id = id;
        this.type = type;
    }

    /** Ore blocks left (0 when mined). */
    /** A deep copy (parts copied) for saving on another thread while the original keeps changing. */
    OreVein snapshot() {
        OreVein v = new OreVein(id, type);
        v.firstSeen = firstSeen;
        v.lastSeen = lastSeen;
        v.minedAt = minedAt;
        v.backAt = backAt;
        v.mined = mined;
        v.minedCount = minedCount;
        for (OreCluster p : parts) v.parts.add(p.copy());
        return v;
    }

    private int[] boxCache;

    /** Forget the cached box: the parts changed ({@link OreSet} calls this wherever it changes them). */
    void invalidate() {
        boxCache = null;
    }

    public int count() {
        int n = 0;
        for (OreCluster p : parts) n += p.count;
        return n;
    }

    /** Box over the parts still holding blocks, or over all parts when the vein is mined (where it was). */
    public int[] box() {
        int[] c = boxCache;
        if (c != null) return c;
        return boxCache = computeBox();
    }

    private int[] computeBox() {
        int[] b = {
            Integer.MAX_VALUE,
            Integer.MIN_VALUE,
            Integer.MAX_VALUE,
            Integer.MIN_VALUE,
            Integer.MAX_VALUE,
            Integer.MIN_VALUE
        }; // minX maxX minY maxY minZ maxZ
        boolean live = false;
        for (OreCluster p : parts) live |= !p.gone;
        for (OreCluster p : parts) {
            if (live && p.gone) continue;
            b[0] = Math.min(b[0], p.minX);
            b[1] = Math.max(b[1], p.maxX);
            b[2] = Math.min(b[2], p.minY);
            b[3] = Math.max(b[3], p.maxY);
            b[4] = Math.min(b[4], p.minZ);
            b[5] = Math.max(b[5], p.maxZ);
        }
        return b;
    }

    public double centerX() {
        int[] b = box();
        return (b[0] + b[1] + 1) / 2.0;
    }

    public double centerY() {
        int[] b = box();
        return (b[2] + b[3] + 1) / 2.0;
    }

    public double centerZ() {
        int[] b = box();
        return (b[4] + b[5] + 1) / 2.0;
    }

    public int minY() {
        return box()[2];
    }

    public int maxY() {
        return box()[3];
    }

    /** Whether any part had an exposed block within 3 blocks of the surface when last scanned. */
    public boolean nearSurface() {
        for (OreCluster p : parts) if (p.nearSurface) return true;
        return false;
    }

    /**
     * Whether the vein shows on that map layer: always on the caves layer; on the surface only when its exposed blocks are within
     * 3 blocks of the surface; on a band when the vein's heights overlap the band's.
     */
    public boolean visibleOn(String layer) {
        if (MapLayers.CAVE.equals(layer)) return true;
        if (MapLayers.SURFACE.equals(layer)) return nearSurface();
        Integer b = MapLayers.bandNumber(layer);
        return b != null && MapLayers.bandMinY(b) <= maxY() && MapLayers.bandMaxY(b) >= minY();
    }

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} (Avalon City) does. */
    public boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }

    /**
     * As {@link #visibleOn(String, String)}; with {@code deepOnSurface} the Surface layer also shows the veins that lie deeper than
     * 3 blocks under the surface (every other layer is unchanged).
     */
    public boolean visibleOn(String world, String layer, boolean deepOnSurface) {
        return (deepOnSurface && MapLayers.SURFACE.equals(layer)) || visibleOn(world, layer);
    }

    public boolean mined() {
        return mined;
    }

    public int minedCount() {
        return minedCount;
    }

    public long minedAt() {
        return minedAt;
    }

    public long backAt() {
        return backAt;
    }
}
