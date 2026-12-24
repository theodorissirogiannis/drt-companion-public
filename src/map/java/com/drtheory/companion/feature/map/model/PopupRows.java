package com.drtheory.companion.feature.map.model;

/** Row geometry shared by the map screen's small pop-ups (the coordinates menu and the two drop-downs): 14 px rows. */
public final class PopupRows {

    public static final int ROW_H = 14;

    private PopupRows() {}

    /** Top edge of a drop-down of {@code n} rows that opens upward from {@code rowY}. */
    public static int top(int rowY, int n) {
        return rowY - n * ROW_H - 2;
    }

    /** Index of the row under the pointer, or -1 when it is outside the box. */
    public static int choice(double mx, double my, int x, int w, int top, int n) {
        if (mx < x || mx >= x + w || my < top || my >= top + n * ROW_H) return -1;
        return (int) ((my - top) / ROW_H);
    }
}
