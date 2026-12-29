package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.world.OutpostAreas;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.domain.world.WorldCatalog.Region;
import com.drtheory.companion.core.domain.world.WorldCatalog.Subregion;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The tier of the area at a spot: the most common tier of its sub-region's densities (pure). */
public final class AreaTier {

    private static final Pattern DENSITY_TIER = Pattern.compile("(\\d):");

    private AreaTier() {}

    /** The tier at ({@code x}, {@code z}): its sub-region's most common density tier, else the sub-region's or region's own, else 0. */
    public static int at(double x, double z) {
        var ref = OutpostAreas.placeOf(x, z);
        if (ref.isPresent()) {
            for (Region r : WorldCatalog.regions()) {
                if (!r.place().name().equals(ref.get().region())) continue;
                for (Subregion s : r.subregions()) {
                    if (!s.place().name().equals(ref.get().subregion())) continue;
                    int common = mostCommon(s.tiers());
                    return common > 0 ? common : s.place().tier();
                }
                if (r.place().tier() > 0) return r.place().tier();
            }
        }
        return WorldCatalog.tierAt((int) Math.floor(x), (int) Math.floor(z));
    }

    /** The tier digit that comes most often before a colon in {@code tiers} ("3:60%, 4:40%"), 0 when none; a tie goes to the digit seen first. */
    static int mostCommon(String tiers) {
        if (tiers == null) return 0;
        int[] counts = new int[10];
        StringBuilder order = new StringBuilder();
        Matcher m = DENSITY_TIER.matcher(tiers);
        while (m.find()) {
            int t = m.group(1).charAt(0) - '0';
            if (counts[t]++ == 0) order.append((char) ('0' + t));
        }
        int best = 0;
        for (int i = 0; i < order.length(); i++) {
            int t = order.charAt(i) - '0';
            if (counts[t] > counts[best]) best = t;
        }
        return best;
    }
}
