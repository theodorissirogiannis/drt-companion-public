package com.drtheory.companion.feature.map.atlas;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The tooltip text of a hovered shape: line 0 is the title; a region says "Region", a sub-region its alignment, densities, outpost and banner. Pure. */
public final class AtlasTooltip {

    public static List<String> lines(AtlasItem it) {
        return lines(it, null);
    }

    /**
     * As {@link #lines(AtlasItem)}; {@code info} is the tiers of a sub-region ({@link SubRegions}), null when not known. A region says
     * "Region", a sub-region "Sub-region, Wilderness" and its density line, then the outpost size and banner of the territory it holds;
     * a leftover outline named after its region says "Region, Wilderness".
     */
    public static List<String> lines(AtlasItem it, SubRegions.Info info) {
        return lines(it, info, "");
    }

    /** As {@link #lines(AtlasItem, SubRegions.Info)}, with a "Levels: ..." line (the ranges of the mobs and elites inside, see RegionRangeFeed) when {@code levels} is not empty. */
    public static List<String> lines(AtlasItem it, SubRegions.Info info, String levels) {
        List<String> out = new ArrayList<>();
        String lv = levels == null || levels.isEmpty() ? null : "Levels: " + levels;
        out.add(it.name());
        Alignment a = SubRegions.alignmentOf(it);
        if (it.layer() == AtlasLayer.MAJOR) {
            out.add("Region");
            if (lv != null) out.add(lv);
            return out;
        }
        if (it.landmark()) { // a landmark: no alignment, density or territory of its own
            out.add("Landmark");
            if (it.mapLayer() != null) out.add("Layer: " + it.mapLayer());
            if (lv != null) out.add(lv);
            return out;
        }
        out.add((it.regionOnly() ? "Region" : "Sub-region") + (a == null ? "" : ", " + a.label));
        if (info != null && info.known())
            out.add((info.fromTerritories() ? "Tiers: " : "") + SubRegions.densityText(info.tiers()));
        if (it.mapLayer() != null) out.add("Layer: " + it.mapLayer());
        if (it.outpostSize() != null) out.add("Outpost size: " + it.outpostSize());
        if (lv != null) out.add(lv);
        if (it.banner() != null) out.add("Banner: " + num(it.banner()[0]) + ", " + num(it.banner()[1]));
        return out;
    }

    private static String num(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    private AtlasTooltip() {}
}
