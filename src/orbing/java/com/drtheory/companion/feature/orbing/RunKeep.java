package com.drtheory.companion.feature.orbing;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the orbing panel's item view steady while a run goes. For a tick the marked item can be unreadable (on the
 * cursor, mid-swap, or its stack replaced); the panel would then show the empty state and no odds. While running, a
 * tick without readable lines shows the last readable one instead, and a readable tick refreshes it. A panel that is
 * not running forgets it.
 */
public final class RunKeep {
    private static OrbSidePanel.@Nullable View lastView;
    private static List<String[]> lastOdds = List.of();
    private static PlanItemReader.@Nullable Gear lastGear;

    /** The view and odds to show: {@code v} and {@code odds}, or the last readable ones when {@code v} has no lines. */
    public static OrbSidePanel.Shown keep(OrbSidePanel.View v, List<String[]> odds) {
        if (!v.running() || v.collapsed()) {
            if (!v.running()) {
                lastView = null;
                lastOdds = List.of();
            }
            return new OrbSidePanel.Shown(v, odds);
        }
        if (!v.rolls().isEmpty()) {
            lastView = v;
            lastOdds = odds;
            return new OrbSidePanel.Shown(v, odds);
        }
        OrbSidePanel.View last = lastView;
        if (last == null || last.type() != v.type()) return new OrbSidePanel.Shown(v, odds);
        return new OrbSidePanel.Shown(v.withItem(last), lastOdds);
    }

    /** The gear the Planner shows: {@code g}, or the last readable gear while a run goes and the item can't be read. */
    public static PlanItemReader.@Nullable Gear keepGear(boolean running, PlanItemReader.@Nullable Gear g) {
        if (!running) {
            lastGear = null;
            return g;
        }
        if (g != null) {
            lastGear = g;
            return g;
        }
        return lastGear;
    }

    private RunKeep() {}
}
