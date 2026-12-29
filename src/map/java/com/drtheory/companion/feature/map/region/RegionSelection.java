package com.drtheory.companion.feature.map.region;

import java.util.Locale;

/** The paint tool's selected name as a filter for what the map shows ("Selected only", the region check). */
public final class RegionSelection {

    /**
     * Whether an entry is the selected name: with a sub-region selected only that one; with a region selected every chunk of the region
     * (its sub-regions and landmarks included). No selection ({@code selArea} null) selects everything, so "Selected only" hides nothing then.
     */
    public static boolean matches(String selArea, String selSub, String area, String sub) {
        if (selArea == null) return true;
        if (area == null || !same(RegionNames.tabArea(selArea), RegionNames.tabArea(area))) return false;
        return selSub == null || selSub.isBlank() || same(selSub, sub);
    }

    private static boolean same(String a, String b) {
        return a != null
                && b != null
                && a.trim().toLowerCase(Locale.ROOT).equals(b.trim().toLowerCase(Locale.ROOT));
    }

    private RegionSelection() {}
}
