package com.drtheory.companion.feature.orbing.model;

import java.util.Locale;

/** The Orbing panel's texts (pure): the header status, the limit, the target cell and the slot hit test. */
public final class OrbPanelLayout {

    private OrbPanelLayout() {}

    /** The header's status text: RUNNING, the stop reason (red unless it carries its own colour) or idle. */
    public static String status(boolean running, String stopReason) {
        return running
                ? "§aRUNNING"
                : stopReason.isEmpty() ? "§7idle" : stopReason.startsWith("§") ? stopReason : "§c" + stopReason;
    }

    /** The orb limit as the panel shows it: "none" for 0. */
    public static String limitText(int limit) {
        return limit == 0 ? "none" : String.format(Locale.ROOT, "%,d", limit);
    }

    /** Whether the pointer is on the 18 px slot whose top-left item pixel is at {@code sx, sy} (screen coordinates). */
    public static boolean overSlot(double mx, double my, int sx, int sy) {
        return mx >= sx - 1 && mx < sx + 17 && my >= sy - 1 && my < sy + 17;
    }

    /** The target cell's text: a dash, or "40% ≥value" with {@code needed} the least value that reaches it. */
    public static String targetText(int target, String needed) {
        return target == 0 ? "—" : target + "% §7≥" + needed;
    }
}
