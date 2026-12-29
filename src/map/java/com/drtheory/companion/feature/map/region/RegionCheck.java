package com.drtheory.companion.feature.map.region;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * The paint tool's "Show missing" check of the development view: names that have no chunk yet, and chunks whose alignment nobody set.
 * Pure.
 */
public final class RegionCheck {

    /** What is missing for one row of the paint list. */
    public enum Flag {
        NONE,
        UNPLACED,
        NO_ALIGNMENT
    }

    /** The lower-case "area|sub" key of a name. */
    public static String key(String area, String sub) {
        return (area == null ? "" : area.trim().toLowerCase(Locale.ROOT)) + "|"
                + (sub == null ? "" : sub.trim().toLowerCase(Locale.ROOT));
    }

    /** The keys of every name that has at least one chunk in {@code chunks}. */
    public static Set<String> placed(Map<Long, List<RegionPaint.Entry>> chunks) {
        Set<String> s = new HashSet<>();
        for (List<RegionPaint.Entry> l : chunks.values())
            for (RegionPaint.Entry e : l) s.add(key(e.area(), e.subregion()));
        return s;
    }

    /**
     * The flag of a list row: a sub-region or landmark without a chunk is {@link Flag#UNPLACED}; a placed sub-region without an alignment is
     * {@link Flag#NO_ALIGNMENT}. Regions and the "(general)" rows are never flagged as unplaced (the general one is made by Fill general).
     */
    public static Flag flag(String area, String sub, RegionAttr attr, Set<String> placed) {
        if (sub == null || sub.isBlank()) return Flag.NONE;
        boolean isPlaced = placed.contains(key(area, sub));
        if (!isPlaced) return RegionGeneral.isGeneral(sub) ? Flag.NONE : Flag.UNPLACED;
        return attr.kind() == RegionAttr.Kind.SUB_REGION && attr.alignment() == null ? Flag.NO_ALIGNMENT : Flag.NONE;
    }

    /**
     * The chunks with no alignment: no entry of the chunk is a sub-region with an alignment (a chunk with only its region, only a landmark or
     * only unaligned sub-regions). With a non-null {@code onlyArea} ("Selected only") only the chunks holding the selected name count.
     */
    public static Set<Long> unaligned(
            Map<Long, List<RegionPaint.Entry>> chunks,
            BiFunction<String, String, RegionAttr> attr,
            String onlyArea,
            String onlySub) {
        Set<Long> out = new HashSet<>();
        for (Map.Entry<Long, List<RegionPaint.Entry>> c : chunks.entrySet()) {
            boolean aligned = false, selected = onlyArea == null;
            for (RegionPaint.Entry e : c.getValue()) {
                if (!selected && RegionSelection.matches(onlyArea, onlySub, e.area(), e.subregion())) selected = true;
                if (e.subregion() == null || e.subregion().isBlank()) continue;
                if (attr.apply(e.area(), e.subregion()).effectiveAlignment() != null) aligned = true;
            }
            if (selected && !aligned) out.add(c.getKey());
        }
        return out;
    }

    private RegionCheck() {}
}
