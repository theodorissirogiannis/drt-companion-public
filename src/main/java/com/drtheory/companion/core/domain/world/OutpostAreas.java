package com.drtheory.companion.core.domain.world;

import com.drtheory.companion.core.domain.world.WorldCatalog.Box;
import com.drtheory.companion.core.domain.world.WorldCatalog.Outpost;
import com.drtheory.companion.core.domain.world.WorldCatalog.Region;
import com.drtheory.companion.core.domain.world.WorldCatalog.Subregion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which tablets can drop where. One rule, shared with the statistics seed ({@code scripts/stats/seed_base_rates.py}): a spot
 * belongs to the smallest non-safe sub-region box holding it, else to the box of the smallest region holding it. A tablet's area
 * is a list of sub-regions (data: {@code tabletAreas} of the base rates); a tablet missing from that data falls back to its
 * outpost's own sub-region.
 */
public final class OutpostAreas {

    /** The sub-region name of a spot inside a region box but in no non-safe sub-region box (the seed writes the same text). */
    public static final String NO_SUBREGION = "(no sub-region)";

    /** A sub-region and its region; {@code subregion} is {@link #NO_SUBREGION} for a spot of the region alone. */
    public record SubRegionRef(String subregion, String region) {}

    private OutpostAreas() {}

    /** The place of ({@code x}, {@code z}) in the bundled catalog. */
    public static Optional<SubRegionRef> placeOf(double x, double z) {
        return placeOf(WorldCatalog.regions(), x, z);
    }

    /** The smallest non-safe sub-region box holding the spot (ties: name, then region), else the smallest region box. */
    public static Optional<SubRegionRef> placeOf(List<Region> regions, double x, double z) {
        SubRegionRef best = null;
        Box bestBox = null;
        String bestRegion = "";
        for (Region r : regions) {
            for (Subregion s : r.subregions()) {
                Box b = s.box();
                if (s.safe() || b == null || !b.contains(x, z)) continue;
                if (best == null
                        || beats(b, s.place().name(), r.place().name(), bestBox, best.subregion(), bestRegion)) {
                    best = new SubRegionRef(s.place().name(), r.place().name());
                    bestBox = b;
                    bestRegion = r.place().name();
                }
            }
        }
        if (best != null) return Optional.of(best);
        Region inRegion = null;
        for (Region r : regions) {
            Box b = r.box();
            if (b != null
                    && b.contains(x, z)
                    && (inRegion == null || b.area() < inRegion.box().area())) inRegion = r;
        }
        return inRegion == null
                ? Optional.empty()
                : Optional.of(new SubRegionRef(NO_SUBREGION, inRegion.place().name()));
    }

    private static boolean beats(Box b, String name, String region, Box other, String otherName, String otherRegion) {
        if (b.area() != other.area()) return b.area() < other.area();
        int byName = name.compareTo(otherName);
        return byName != 0 ? byName < 0 : region.compareTo(otherRegion) < 0;
    }

    /** The tablets that can drop at the spot by the bundled catalog and the given areas. */
    public static List<String> tabletsAt(double x, double z, Map<String, List<SubRegionRef>> areas) {
        return tabletsAt(WorldCatalog.regions(), x, z, areas);
    }

    /**
     * The tablets whose area holds the spot's place: those of {@code areas}, and for a tablet the map lacks, the sub-region of
     * each outpost that lists it. "Abandoned Wealth" has no area (the seed skips it too). Empty when the spot is in no region.
     */
    public static List<String> tabletsAt(
            List<Region> regions, double x, double z, Map<String, List<SubRegionRef>> areas) {
        Optional<SubRegionRef> place = placeOf(regions, x, z);
        if (place.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, List<SubRegionRef>> e : areas.entrySet()) {
            if (!isAbandon(e.getKey()) && e.getValue().contains(place.get()) && !out.contains(e.getKey())) {
                out.add(e.getKey());
            }
        }
        for (Region r : regions) {
            for (Outpost o : r.outposts()) {
                SubRegionRef own = new SubRegionRef(o.subregion(), r.place().name());
                if (!own.equals(place.get())) continue;
                for (String t : o.tablets()) {
                    if (!isAbandon(t) && !areas.containsKey(t) && !out.contains(t)) out.add(t);
                }
            }
        }
        return out;
    }

    private static boolean isAbandon(String tablet) {
        return tablet.toLowerCase(java.util.Locale.ROOT).contains("abandon");
    }
}
