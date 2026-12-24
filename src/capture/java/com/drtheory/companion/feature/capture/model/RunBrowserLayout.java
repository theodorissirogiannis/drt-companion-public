package com.drtheory.companion.feature.capture.model;

/**
 * Where the run browser's panes sit (pure): the list's width and the detail pane's box, from the window's frame, and the
 * detail pane's scroll maths.
 *
 * @param listW the run list's width from the window's left edge
 * @param dx the detail pane's left edge
 * @param dy the detail pane's top edge
 * @param dw the detail pane's width
 * @param dh the detail pane's height
 */
public record RunBrowserLayout(int listW, int dx, int dy, int dw, int dh) {

    /** The window's widest width: the list beside the details has room for a run's whole row. */
    public static final int MAX_W = 780;

    /** The layout in a window at {@code px}, {@code py} of {@code pw} by {@code ph}. */
    public static RunBrowserLayout of(int px, int py, int pw, int ph) {
        int listW = Math.max(130, pw * 2 / 5);
        return new RunBrowserLayout(listW, px + listW + 8, py + 24, pw - listW - 14, ph - 24 - 30);
    }

    /** How many list rows of {@code itemH} px fit in a window {@code ph} tall. */
    public static int visibleRows(int ph, int itemH) {
        return (ph - 24 - 30) / itemH;
    }

    /** The farthest the detail pane scrolls for content {@code detailHeight} tall. */
    public int maxDetailScroll(int detailHeight) {
        return Math.max(0, detailHeight - (dh - 4));
    }

    /** Whether a pointer at {@code mx} is over the list (a window at {@code px}). */
    public boolean overList(double mx, int px) {
        return mx < px + listW;
    }

    /** "3 runs", "1 run". */
    public static String countLabel(int runs) {
        return runs + " run" + (runs == 1 ? "" : "s");
    }
}
