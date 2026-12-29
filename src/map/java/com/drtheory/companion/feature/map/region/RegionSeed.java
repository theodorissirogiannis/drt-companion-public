package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasItem;
import com.drtheory.companion.feature.map.atlas.AtlasLayer;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * "Start from current borders" of the development view (plan region-dev-view): the region and sub-region the map resolves for every chunk,
 * by the rule of {@link RegionMerge} (samples, then painted chunks, then the wiki outlines of the bundled region data). Pure.
 */
public final class RegionSeed {

    /**
     * The merged entries, all heights. Names are the region tab's spelling ({@link RegionNames#tabArea}).
     *
     * @param samples chunks the region tab was sampled in
     * @param painted the effective painted entries
     * @param outline wiki outline chunks, each {@code {area, sub or null}}
     */
    public static Map<Long, RegionPaint.Entry> merge(
            Map<Long, RegionGrid.Key> samples,
            Map<Long, RegionPaint.Entry> painted,
            Map<Long, String[]> outline,
            long now) {
        Map<Long, RegionPaint.Entry> out = new HashMap<>();
        outline.forEach((pos, a) -> {
            if (a[0] != null && !a[0].isBlank())
                out.put(
                        pos,
                        new RegionPaint.Entry(RegionNames.tabArea(a[0]), blank(a[1]) ? null : a[1], now, null, null));
        });
        painted.forEach((pos, e) -> out.put(pos, new RegionPaint.Entry(e.area(), e.subregion(), now, null, null)));
        samples.forEach((pos, k) -> {
            if (k.area() != null && !k.area().isBlank())
                out.put(pos, new RegionPaint.Entry(k.area(), blank(k.region()) ? null : k.region(), now, null, null));
        });
        return out;
    }

    /**
     * The alignment of each sub-region the region tab showed, from its zone icon ({@link Alignment#ofZoneIcon}), keyed by
     * {@link RegionRanges#key}; a sub-region whose chunks disagree, or whose icon is none of the four, is left out (unset).
     */
    public static Map<String, Alignment> alignments(Map<Long, RegionGrid.Key> samples) {
        Map<String, Alignment> out = new HashMap<>();
        Set<String> mixed = new HashSet<>();
        for (RegionGrid.Key k : samples.values()) {
            if (blank(k.area()) || blank(k.region())) continue;
            String key = RegionRanges.key(k.area(), k.region());
            Alignment a = Alignment.ofZoneIcon(k.zone());
            if (a == null) {
                mixed.add(key);
                continue;
            }
            Alignment old = out.putIfAbsent(key, a);
            if (old != null && old != a) mixed.add(key);
        }
        out.keySet().removeAll(mixed);
        return out;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** The wiki outlines of a world as chunks: the region (major layer) holding the chunk centre and the smallest sub-region outline there. */
    public static Map<Long, String[]> outlineChunks(AtlasData data, String world) {
        Map<Long, String[]> out = new HashMap<>();
        if (data == null || world == null) return out;
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        boolean any = false;
        for (AtlasLayer l : new AtlasLayer[] {AtlasLayer.MAJOR, AtlasLayer.NAMED}) {
            for (AtlasItem it : data.items(world, l)) {
                if (!it.hasShape()) continue;
                any = true;
                minX = Math.min(minX, it.minX());
                minZ = Math.min(minZ, it.minZ());
                maxX = Math.max(maxX, it.maxX());
                maxZ = Math.max(maxZ, it.maxZ());
            }
        }
        if (!any) return out;
        for (int cz = (int) Math.floor(minZ / 16.0); cz <= (int) Math.floor(maxZ / 16.0); cz++) {
            for (int cx = (int) Math.floor(minX / 16.0); cx <= (int) Math.floor(maxX / 16.0); cx++) {
                double x = cx * 16 + 8, z = cz * 16 + 8;
                AtlasItem n = data.namedAt(world, x, z, true);
                String region = data.regionAt(world, x, z);
                if (region == null && n != null) region = n.regionOnly() ? n.name() : n.region();
                if (region == null) continue;
                out.put(RegionPaint.pack(cx, cz), new String[] {region, n == null || n.regionOnly() ? null : n.name()});
            }
        }
        return out;
    }

    private RegionSeed() {}
}
