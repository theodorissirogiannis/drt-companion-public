package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.feature.map.region.RegionAttr;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionPaint;
import java.util.ArrayList;
import java.util.List;

/** Pure operations of the paint panel on the development view (plan region-dev-view D13-D15). */
public final class RegionDevOps {

    public enum NewResult {
        ADDED,
        EXISTS,
        EMPTY,
        NEEDS_REGION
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
