package com.drtheory.companion.feature.augment.model;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.ROW;
import static com.drtheory.companion.ui.PanelDraw.W;

/** The Augment panel's measures (pure): its height, the rarity radios' columns, the hit tests and the gem limit steps. */
public final class AugmentPanelLayout {

    /** One rarity radio's width and the red box's width. */
    public static final int RADIO_W = 11, MUST_W = 12;

    private static final long MAX_LIMIT = 10_000_000L;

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
