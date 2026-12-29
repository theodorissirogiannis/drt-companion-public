package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.feature.map.SpatialIndex;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * A chest's tier, derived from the mob spawn areas observed around it (a chest guards the mobs of its camp), not from the
 * nearest wiki sub-region centre. Pure (no Minecraft types).
 * <ol>
 * <li>Take the spawn areas with a known tier within {@value #NEAR_H} blocks horizontally (to the area's centre) and {@value #NEAR_V}
 *     vertically (to the area's height range). Among those within the nearest one's distance + {@value #BAND} blocks, the most
 *     common tier wins; on a tie, the tier of the nearest area of the tied tiers.</li>
 * <li>No area that close: the nearest area within {@value #FAR_H} blocks.</li>
 * <li>No area at all: the wiki tier given by the caller (Andalucia only), else 0.</li>
 * </ol>
 */
public final class ChestTiers {

    public static final double NEAR_H = 24, NEAR_V = 12, BAND = 6, FAR_H = 48;

    /** The areas worth asking: those with a known tier, filed by their box. */
    public static SpatialIndex<SpawnArea> index(Collection<SpawnArea> areas) {
        SpatialIndex<SpawnArea> idx = new SpatialIndex<>();
        for (SpawnArea a : areas) {
            if (a.tier() < 1) continue;
            idx.add(a, (int) Math.floor(a.minX()), (int) Math.floor(a.minZ()), (int) Math.floor(a.maxX()), (int)
                    Math.floor(a.maxZ()));
        }
        return idx;
    }

    /** The tier for a chest at (x, y, z) given the filed areas; {@code wikiTier} is the fallback when no area is near. */
    public static int derive(double x, double y, double z, SpatialIndex<SpawnArea> areas, int wikiTier) {
        List<SpawnArea> near = new ArrayList<>();
        List<Double> dist = new ArrayList<>();
        areas.query(x - FAR_H, z - FAR_H, x + FAR_H, z + FAR_H, a -> {
            double d = Math.hypot(a.centerX() - x, a.centerZ() - z);
            if (d <= FAR_H && a.vGap(y) <= NEAR_V) {
                near.add(a);
                dist.add(d);
            }
        });
        if (near.isEmpty()) return Math.max(0, wikiTier);
        double nearest = Double.MAX_VALUE;
        for (double d : dist) nearest = Math.min(nearest, d);
        if (nearest > NEAR_H) { // nothing close: the nearest one within FAR_H decides
            int best = 0;
            double bd = Double.MAX_VALUE;
            for (int i = 0; i < near.size(); i++)
                if (dist.get(i) < bd) {
                    bd = dist.get(i);
                    best = near.get(i).tier();
                }
            return best;
        }
        int[] count = new int[6];
        double[] first = new double[6];
        Arrays.fill(first, Double.MAX_VALUE);
        for (int i = 0; i < near.size(); i++) {
            double d = dist.get(i);
            if (d > NEAR_H || d > nearest + BAND) continue;
            int t = Math.max(1, Math.min(5, near.get(i).tier()));
            count[t]++;
            first[t] = Math.min(first[t], d);
        }
        int win = 0;
        for (int t = 1; t <= 5; t++) {
            if (count[t] == 0) continue;
            if (win == 0 || count[t] > count[win] || (count[t] == count[win] && first[t] < first[win])) win = t;
        }
        return win;
    }

    private ChestTiers() {}
}
