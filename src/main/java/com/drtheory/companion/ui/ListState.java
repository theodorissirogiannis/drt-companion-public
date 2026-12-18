package com.drtheory.companion.ui;

/**
 * Selection and scroll of a list with a detail pane beside it (pure): the selected index, how far the list and the
 * detail pane are scrolled, and the hit-testing of the list rows. The list screens (Augment runs, Orbing runs, Shops,
 * Run history) hold one each.
 */
public final class ListState {

    private int selected;
    private int listScroll;
    private int detailScroll;

    public int selected() {
        return selected;
    }

    public int listScroll() {
        return listScroll;
    }

    public int detailScroll() {
        return detailScroll;
    }

    /** Selects row {@code i}; the detail pane scrolls back to its top. */
    public void select(int i) {
        selected = i;
        detailScroll = 0;
    }

    /** Keeps the selection inside a list of {@code size} rows (0 when it is empty). */
    public void clamp(int size) {
        selected = Math.min(selected, Math.max(0, size - 1));
    }

    /** Scrolls the list by {@code dir} rows, between the top and the last full page. */
    public void scrollList(int dir, int size, int visible) {
        listScroll = Math.max(0, Math.min(Math.max(0, size - visible), listScroll + dir));
    }

    /** Pulls the list scroll back after the list got shorter. */
    public void clampListScroll(int size, int visible) {
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, size - visible)));
    }

    /** Scrolls the detail pane by {@code delta} px or lines, between 0 and {@code max}. */
    public void scrollDetail(int delta, int max) {
        detailScroll = Math.max(0, Math.min(max, detailScroll + delta));
    }

    /** Sets the detail scroll (a pane clamps it after it measured its content). */
    public void detailScroll(int v) {
        detailScroll = v;
    }

    /** Scrolls the list just enough to show row {@code i}. */
    public void reveal(int i, int visible) {
        if (i < listScroll) listScroll = i;
        if (i >= listScroll + visible) listScroll = i - visible + 1;
    }

    /** How many rows of {@code itemH} px fit between {@code top} and {@code bottom} (at least one). */
    public static int visibleItems(int top, int bottom, int itemH) {
        return Math.max(1, (bottom - top) / itemH);
    }

    /**
     * The row under the pointer, or -1: the pointer is inside {@code left..right} (both ends included) and from
     * {@code top} down to {@code bottom} (excluded), on one of the {@code visible} rows that exist.
     */
    public int indexAt(
            double mx, double my, int left, int right, int top, int bottom, int itemH, int visible, int size) {
        if (mx < left || mx > right || my < top || my >= bottom) return -1;
        int row = (int) ((my - top) / itemH);
        int i = row + listScroll;
        return row < visible && i < size ? i : -1;
    }
}
