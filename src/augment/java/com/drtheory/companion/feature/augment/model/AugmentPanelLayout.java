package com.drtheory.companion.feature.augment.model;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.ROW;
import static com.drtheory.companion.ui.PanelDraw.W;

/** The Augment panel's measures (pure): its height, the rarity radios' columns, the hit tests and the gem limit steps. */
public final class AugmentPanelLayout {

    /** One rarity radio's width and the red box's width. */
    public static final int RADIO_W = 11, MUST_W = 12;

    private static final long MAX_LIMIT = 10_000_000L;

    /**
     * How the panel is laid out: {@code compact} puts the controls, the stats (one column, one stat per row) and the log in a left
     * column and the status and the odds in a right column of the same box, so the whole panel fits the room under the dialog (no
     * scrolling); otherwise the one-column layout (the host scrolls it, the odds are its last section). {@code logLines} is the
     * number of run log lines shown.
     */
    public record Plan(boolean compact, int logLines) {}

    /** The one-column layout the host scrolls. */
    public static final Plan CLASSIC = new Plan(false, 6);

    /**
     * Estimated pixel measures of the compact layout (the host's metrics: ROW 11, button and field 14, grid gap 3, panel padding 5,
     * split gap 4; a tier button is a glyph and 2 x 5 of padding, about 18 wide).
     */
    static final int LEFT_W = 250,
            ODDS_W = 185,
            CHROME_W = 10,
            SPLIT_GAP = 4,
            BTN_H = 14,
            GRID_GAP = 3,
            SLACK = 6,
            MIN_LOG = 1,
            MAX_LOG = 6,
            MIN_H = 150;

    /** The control rows of the left column: limit and reroll cost; the sets with Start and Augment x1. */
    public static final int CONTROL_ROWS = 2;

    /** The width of a stat's name column: {@code AugmentSidePanel.NAME_MAX} characters of the host's font. */
    public static final int NAME_W = 80;

    /** The status lines at the top of the right column (status, item tier, spent), above the odds. */
    public static final int STATUS_LINES = 3;

    /** The height of the compact panel (estimated): padding and title, the control rows, one row per stat, the log. */
    public static int compactHeight(int statCount, int logLines) {
        int grids = CONTROL_ROWS + statCount;
        int stats = statCount == 0 ? ROW : statCount * BTN_H;
        return 2 * PAD + ROW + CONTROL_ROWS * BTN_H + stats + (grids - 1) * GRID_GAP + logLines * ROW + SLACK;
    }

    /** The odds rows that fit beside the left column of a compact panel with {@code logLines} log lines, after the status lines. */
    public static int oddsRows(int statCount, int logLines) {
        int inner = compactHeight(statCount, logLines) - 2 * PAD - ROW - SLACK;
        return Math.max(0, inner / ROW - STATUS_LINES);
    }

    /** The estimated width of the compact panel: the left column, the odds beside it and the padding. */
    public static int compactWidth() {
        return CHROME_W + LEFT_W + SPLIT_GAP + ODDS_W;
    }

    /** The width of the left column (the host's split gives the odds the rest). */
    public static int leftWidth() {
        return LEFT_W;
    }

    /**
     * The layout for {@code statCount} stats in an area {@code availW} wide and {@code roomH} high (the free area under the dialog's
     * buttons; {@code availW} 0 when there is none): compact when the area holds {@link #compactWidth()} x {@value #MIN_H} and the
     * panel fits with at least one log line, else {@link #CLASSIC}.
     */
    public static Plan plan(int statCount, int availW, int roomH) {
        if (availW < compactWidth() || roomH < MIN_H) return CLASSIC;
        int base = compactHeight(statCount, 0);
        if (base + MIN_LOG * ROW > roomH) return CLASSIC;
        return new Plan(true, Math.min(MAX_LOG, (roomH - base) / ROW));
    }

    private AugmentPanelLayout() {}

    /** Whether the pointer is in the rectangle {@code x, y} of {@code w} by {@code h} (right and bottom excluded). */
    public static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Whether the pointer is in the panel at {@code px, py}, {@code ph} tall. */
    public static boolean inPanel(double mx, double my, int px, int py, int ph) {
        return inRect(mx, my, px, py, W, ph);
    }

    /** Whether the pointer is on the attribute row at {@code y} of a panel at {@code x}. */
    public static boolean overRow(double mx, double my, int x, int y) {
        return inRect(mx, my, x + PAD, y, W - 2 * PAD, ROW);
    }

    /** The panel's height before it is measured: at least last frame's, else room for the rows and the log. */
    public static int height(int measured, int statCount, int logLines) {
        return Math.max(measured, 150 + Math.max(1, statCount) * ROW + logLines * 9);
    }

    /** The first rarity with a radio: mythic items have Mythic only. */
    public static int radioFrom(boolean mythic) {
        return mythic ? 6 : 1;
    }

    /** The last rarity with a radio. */
    public static int radioTo(boolean mythic) {
        return mythic ? 6 : 5;
    }

    /** The x of the first radio in a panel at {@code x}. */
    public static int radioX(int x, boolean mythic) {
        return x + W - PAD - MUST_W - (radioTo(mythic) - radioFrom(mythic) + 1) * RADIO_W;
    }

    /** The red box's x, given the first radio's x. */
    public static int mustX(int radioX, boolean mythic) {
        return radioX + (radioTo(mythic) - radioFrom(mythic) + 1) * RADIO_W + 2;
    }

    /** The gem limit after a click on - or +: steps of 500 (5000 with Shift), at least one step, at most 10 million. */
    public static long limitAfter(long current, boolean plus, boolean shift) {
        long step = shift ? 5000 : 500;
        return Math.max(step, Math.min(MAX_LIMIT, current + (plus ? step : -step)));
    }
}
