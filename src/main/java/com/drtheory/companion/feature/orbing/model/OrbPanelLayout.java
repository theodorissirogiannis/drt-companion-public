package com.drtheory.companion.feature.orbing.model;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.ROW;

/** The Orbing panel's measures and texts (pure): heights, hit tests, the header status and the orb type tabs. */
public final class OrbPanelLayout {

    /** The collapsed handle's size. */
    public static final int HANDLE_W = 20, HANDLE_H = 36;

    /** An orb type tab's width and the gap between tabs. */
    public static final int TAB_W = 52, TAB_GAP = 2;

    private OrbPanelLayout() {}

    /** Whether the pointer is in the rectangle {@code x, y} of {@code w} by {@code h} (right and bottom excluded). */
    public static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /**
     * Whether the pointer is over the panel (or its handle when collapsed) at {@code px, py}, {@code ph} tall; false
     * when it is not drawn.
     */
    public static boolean inPanel(
            boolean drawn, boolean shown, int panelW, double mx, double my, int px, int py, int ph) {
        return drawn && inRect(mx, my, px, py, shown ? panelW : HANDLE_W, ph);
    }

    /** The panel's height before it is measured: at least last frame's, else room for the rows and the log. */
    public static int height(int measured, int rows, int logLines) {
        return Math.max(measured, 150 + Math.max(1, rows) * ROW + logLines * 9);
    }

    /** The header's status text: RUNNING, the stop reason (red unless it carries its own colour) or idle. */
    public static String status(boolean running, String stopReason) {
        return running
                ? "§aRUNNING"
                : stopReason.isEmpty() ? "§7idle" : stopReason.startsWith("§") ? stopReason : "§c" + stopReason;
    }

    /** The orb limit as the panel shows it: "none" for 0. */
    public static String limitText(int limit) {
        return limit == 0 ? "none" : String.format("%,d", limit);
    }

    /** The x of orb type tab {@code ordinal} in a panel at {@code x}. */
    public static int tabX(int x, int ordinal) {
        return x + PAD + ordinal * (TAB_W + TAB_GAP);
    }

    /** The x of the orb count beside the tabs, for {@code tabs} tabs. */
    public static int countX(int x, int tabs) {
        return x + PAD + tabs * (TAB_W + TAB_GAP) + 4;
    }

    /** The x that centres a label {@code labelPx} wide (at 0.75 scale) in the tab at {@code tx}. */
    public static int tabLabelX(int tx, int fontWidth) {
        return tx + (TAB_W - (int) Math.ceil(fontWidth * 0.75F)) / 2;
    }

    /** Whether the pointer is on a roll row at {@code y} of a panel at {@code x}. */
    public static boolean overRow(double mx, double my, int x, int y, int panelW) {
        return inRect(mx, my, x + PAD, y, panelW - 2 * PAD, ROW);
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
