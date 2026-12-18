package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.text.Parse;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * What the map says about a sub-region beyond its outline: the tiers and mob densities it holds ("T1 Very Low · T1 Low · T2 Mid"), its
 * colour and whether the tier / alignment filters let it through, as the owner's webapp does (regions.js). The tiers come with the bundled
 * region data itself ({@link AtlasItem#tiers}: the webapp's, or rebuilt from sampled mob levels by scripts/map/gen_subregions.py); a
 * tier without a density ("3:", from a territory) is shown as just "T3"; one with no tiers always passes the tier filter. Pure.
 */
public final class SubRegions {

    /** One tier with its density ({@code null} when only the tier is known, from a territory). */
    public record TierDensity(int tier, String density) {
        int rank() {
            return densityRank(density);
        }
    }

    /** The tiers of a sub-region ({@code fromTerritories}: only tiers, no density: they come from the territories inside it); {@code tiers} may be empty. */
    public record Info(List<TierDensity> tiers, boolean fromTerritories) {
        public static final Info NONE = new Info(List.of(), false);

        public boolean known() {
            return !tiers.isEmpty();
        }
    }

    public static int densityRank(String density) {
        if (density == null) return 0;
        return switch (density.strip().toLowerCase(Locale.ROOT)) {
            case "very low" -> 1;
            case "low" -> 2;
            case "mid" -> 3;
            case "high" -> 4;
            case "highest" -> 5;
            default -> 0;
        };
    }

    /** "3:High,4:Low" is {T3 High, T4 Low}; "" and anything unreadable give an empty list. Sorted by tier, then density. */
    public static List<TierDensity> parseTiers(String s) {
        List<TierDensity> out = new ArrayList<>();
        if (s == null) return out;
        for (String part : s.split(",")) {
            int c = part.indexOf(':');
            if (c <= 0) continue;
            int tier = Parse.intOf(part.substring(0, c).strip()).orElse(0); // not a number: the part is skipped
            String d = part.substring(c + 1).strip();
            if (tier >= 1 && tier <= 5) out.add(new TierDensity(tier, d.isEmpty() ? null : d));
        }
        return sorted(out);
    }

    private static List<TierDensity> sorted(List<TierDensity> in) {
        List<TierDensity> out = new ArrayList<>(new LinkedHashSet<>(in));
        out.sort(Comparator.comparingInt(TierDensity::tier).thenComparingInt(TierDensity::rank));
        return List.copyOf(out);
    }

    /** "T1 Very Low · T1 Low · T2 Mid" (a tier without a density is just "T2"); empty for none. */
    public static String densityText(List<TierDensity> tiers) {
        StringBuilder sb = new StringBuilder();
        for (TierDensity t : sorted(tiers)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append('T').append(t.tier());
            if (t.density() != null) sb.append(' ').append(t.density());
        }
        return sb.toString();
    }

    /** The highest tier named in a tiers string ("2:Low,3:Mid" is 3), 0 for none. */
    public static int highestTier(String tiers) {
        int best = 0;
        for (TierDensity t : parseTiers(tiers)) best = Math.max(best, t.tier());
        return best;
    }

    /** The tiers of a sub-region item; none for a region. */
    public static Info infoOf(AtlasItem it) {
        List<TierDensity> list = parseTiers(it.tiers());
        if (list.isEmpty()) return Info.NONE;
        boolean noDensity = true;
        for (TierDensity t : list) if (t.density() != null) noDensity = false;
        return new Info(list, noDensity);
    }

    /** The highest tier of the sub-region (ties: the higher density), 0 when none. */
    public static int anchorTier(Info info) {
        TierDensity best = null;
        for (TierDensity t : info.tiers()) {
            if (best == null || t.tier() > best.tier() || t.tier() == best.tier() && t.rank() > best.rank()) best = t;
        }
        return best == null ? 0 : best.tier();
    }

    /** The alignment of an item (its webapp word), null when it has none. */
    public static Alignment alignmentOf(AtlasItem it) {
        return Alignment.of(it.alignment());
    }

    /** The switches of the Sub-Regions mode's filter panel: tiers T1..T5 and the four alignments, all on by default. */
    public static final class Filter {
        private final boolean[] tier = {true, true, true, true, true, true};
        private final boolean[] align = {true, true, true, true};

        public boolean tierOn(int t) {
            return t >= 1 && t <= 5 && tier[t];
        }

        public void setTier(int t, boolean on) {
            if (t >= 1 && t <= 5) tier[t] = on;
        }

        public boolean alignOn(Alignment a) {
            return align[a.ordinal()];
        }

        public void setAlign(Alignment a, boolean on) {
            align[a.ordinal()] = on;
        }

        /** A sub-region passes the tier filter when it holds at least one enabled tier (no tier data: always), and the alignment filter by its alignment (unknown: always). */
        public boolean passes(Info info, Alignment a) {
            if (a != null && !alignOn(a)) return false;
            if (!info.known()) return true;
            for (TierDensity t : info.tiers()) if (tierOn(t.tier())) return true;
            return false;
        }
    }

    private SubRegions() {}
}
