package com.drtheory.companion.feature.map.obs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure operations of the paint panel on the development view (plan region-dev-view D13-D15). */
public final class RegionDevOps {

    public enum NewResult {
        ADDED,
        EXISTS,
        EMPTY,
        NEEDS_REGION
    }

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

    /** Empties the painting as one undoable step; returns how many chunks were removed. Names and attributes stay. */
    public static int clear(RegionPaint paint, PaintHistory history) {
        List<Long> all = new ArrayList<>(paint.snapshot().keySet());
        if (all.isEmpty()) return 0;
        history.begin();
        for (long pos : all) {
            history.touch(paint, pos);
            paint.set(pos, List.of());
        }
        history.end(paint);
        return all.size();
    }

    /**
     * Adds a name to the development view before any chunk is painted. A region (kind Region) is a new area; a sub-region or landmark goes under
     * {@code selArea}. The name is declared in the dev view and its kind set.
     */
    public static NewResult addName(RegionDev dev, String selArea, String typed, RegionAttr.Kind kind) {
        String name = typed == null ? "" : typed.trim();
        if (name.isEmpty()) return NewResult.EMPTY;
        String area, sub;
        if (kind == RegionAttr.Kind.REGION) {
            area = name;
            sub = null;
        } else {
            if (selArea == null || selArea.isBlank()) return NewResult.NEEDS_REGION;
            area = selArea;
            sub = name;
        }
        if (!dev.declare(area, sub)) return NewResult.EXISTS;
        if (sub != null) dev.setKind(area, sub, kind);
        return NewResult.ADDED;
    }

    private RegionDevOps() {}
}
