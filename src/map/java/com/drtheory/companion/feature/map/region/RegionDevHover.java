package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.ArrayList;
import java.util.List;

/**
 * The hover text of a development-view chunk (plan region-dev-view D9): every region, sub-region and landmark the chunk holds, each with its
 * kind, layer, alignment and level ranges, so overlapping sub-regions show at once. Pure.
 */
public final class RegionDevHover {

    /** One block of lines per entry, sub-regions first, then landmarks, then the region; empty for no entries. */
    public static List<String> lines(List<RegionPaint.Entry> entries, RegionDev dev, RegionRanges.Result ranges) {
        List<RegionPaint.Entry> sorted = new ArrayList<>(entries);
        sorted.sort((a, b) -> Integer.compare(rank(a, dev), rank(b, dev)));
        List<String> out = new ArrayList<>();
        for (RegionPaint.Entry e : sorted) {
            boolean sub = e.subregion() != null && !e.subregion().isBlank();
            RegionAttr at = dev.attr(e.area(), sub ? e.subregion() : null);
            out.add(sub ? e.subregion() + "  (" + e.area() + ")" : e.area());
            out.add(at.summary());
            String lv = RegionRanges.text(ranges.active(e.area(), sub ? e.subregion() : null));
            out.add("Levels: " + (lv.isEmpty() ? "unknown" : lv));
        }
        return out;
    }

    private static int rank(RegionPaint.Entry e, RegionDev dev) {
        boolean sub = e.subregion() != null && !e.subregion().isBlank();
        if (!sub) return 2;
        return dev.attr(e.area(), e.subregion()).kind() == RegionAttr.Kind.LANDMARK ? 1 : 0;
    }

    /** The entry names on one line for the bottom bar ("Cyrene › Plains, Cyrene › Mine"). */
    public static String names(List<RegionPaint.Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (RegionPaint.Entry e : entries) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.label());
        }
        return sb.toString();
    }

    private RegionDevHover() {}
}
