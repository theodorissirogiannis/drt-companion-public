package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.feature.map.region.RegionDevHover;
import com.drtheory.companion.feature.map.region.RegionGrid;
import com.drtheory.companion.feature.map.region.RegionPaint;
import java.util.List;

/** The cursor readout line of paint mode. */
public final class PaintReadout {

    public static final String HELP =
            "§7Paint regions: right-drag paints (Erase toggle erases) · left-drag pans · Ctrl+Z / Ctrl+Y undo / redo · B / F / E tools · 1 / 3 / 5 brush · Esc leaves";

    private PaintReadout() {}

    /**
     * The line for the chunk under the cursor: its coordinates, what the painted (or dev) view and the observed regions say,
     * a conflict note and, in the dev view, the levels ({@code levels} null = not shown).
     */
    public static String chunkLine(
            int cx,
            int cz,
            boolean dev,
            RegionGrid.Key observed,
            RegionPaint.Entry e,
            List<RegionPaint.Entry> many,
            boolean conflict,
            String levels) {
        StringBuilder sb = new StringBuilder("§fchunk ")
                .append(cx)
                .append(", ")
                .append(cz)
                .append(" §7(x ")
                .append(cx * 16)
                .append("..")
                .append(cx * 16 + 15)
                .append(", z ")
                .append(cz * 16)
                .append("..")
                .append(cz * 16 + 15)
                .append(")");
        if (many.size() > 1)
            sb.append("  §8|  §7dev view: §b")
                    .append(RegionDevHover.names(many)); // overlapping sub-regions: all of them
        else
            sb.append("  §8|  §7")
                    .append(dev ? "dev view" : "painted")
                    .append(": §b")
                    .append(
                            e == null
                                    ? "§7none"
                                    : e.label() + (e.allY() ? "" : " §7(Y " + e.yMin() + "–" + e.yMax() + ")"));
        sb.append("  §8|  §7observed: §b").append(observed == null ? "§7none" : observed.label());
        if (conflict) sb.append("  §c! conflict, the observed one wins");
        if (levels != null) sb.append("  §8|  §7levels: §f").append(levels.isEmpty() ? "§7unknown" : levels);
        return sb.toString();
    }
}
