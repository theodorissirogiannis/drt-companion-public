package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.obs.PaintHistory;
import com.drtheory.companion.feature.map.obs.RegionPaint;
import java.util.List;

/** Paints or erases a list of chunks for the Paint regions tool, recording each touched chunk in the undo history. */
public final class PaintBrush {

    private PaintBrush() {}

    public static boolean same(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static RegionPaint.Entry bandEntry(RegionPaint paint, long pos, Integer[] y) {
        for (RegionPaint.Entry e : paint.get(pos)) if (e.sameBand(y[0], y[1])) return e;
        return null;
    }

    private static RegionPaint.Entry namedEntry(RegionPaint paint, long pos, Integer[] y, String area, String sub) {
        for (RegionPaint.Entry e : paint.get(pos))
            if (e.sameBand(y[0], y[1]) && same(e.area(), area) && same(e.subregion(), sub)) return e;
        return null;
    }

    /**
     * Applies the stroke to the chunks. {@code y} is the band the edit applies to (min, max; both null = all heights). Erasing
     * skips chunks without an entry of that band; painting skips chunks already holding the same name.
     */
    public static void apply(
            RegionPaint paint,
            PaintHistory h,
            List<Long> chunks,
            Integer[] y,
            boolean erasing,
            String selArea,
            String selSub,
            long now) {
        for (long pos : chunks) {
            if (erasing) {
                if (bandEntry(paint, pos, y) == null) continue;
                h.touch(paint, pos);
                if (paint.multi() && selArea != null)
                    paint.erase(pos, y[0], y[1], selArea, selSub); // the dev view erases the selected name only
                else paint.erase(pos, y[0], y[1]);
            } else {
                RegionPaint.Entry cur = bandEntry(paint, pos, y);
                if (paint.multi())
                    cur = namedEntry(
                            paint, pos, y, selArea,
                            selSub); // overlapping sub-regions: only the same name is "already painted"
                if (cur != null && same(cur.area(), selArea) && same(cur.subregion(), selSub)) continue;
                h.touch(paint, pos);
                paint.paint(pos, new RegionPaint.Entry(selArea, selSub, now, y[0], y[1]));
            }
        }
    }
}
