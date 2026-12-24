package com.drtheory.companion.feature.map;

/**
 * The geometry of the fullscreen map's popovers and flyouts, apart from the drawing, so it can be tested: where a box that opens
 * upward from a button goes, where a flyout goes next to its parent row (right of the popover, flipped to the left when it would
 * leave the screen, clamped vertically), how a long list wraps into columns and which row or cell a point hits. Pure.
 */
public final class MenuGeom {

    /** A box. */
    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    /**
     * A box of {@code w} x {@code h} that opens upward from a button whose top edge is {@code btnTop} and left edge {@code btnX}, kept
     * inside the bounds ({@code bx0 .. bx1}, {@code by0 .. by1}): it ends 2 px above the button, is shifted left when it would pass
     * the right edge and cut at the top (its height is then reduced).
     */
    public static Rect above(int btnX, int btnTop, int w, int h, int bx0, int by0, int bx1, int by1) {
        int x = Math.max(bx0, Math.min(btnX, bx1 - w));
        int bottom = btnTop - 2;
        int top = Math.max(by0, bottom - h);
        return new Rect(x, top, w, bottom - top);
    }

    /**
     * The flyout of a parent row: top aligned with the row and flush with the popover's right edge; when it would pass the right
     * bound it goes to the popover's left side instead; shifted up when its bottom would pass the lower bound; never above {@code by0}.
     */
    public static Rect flyout(Rect popover, int rowY, int w, int h, int bx0, int by0, int bx1, int by1) {
        int x = popover.right() + 1;
        if (x + w > bx1) x = popover.x() - w - 1;
        x = Math.max(bx0, x);
        int y = rowY;
        if (y + h > by1) y = by1 - h;
        y = Math.max(by0, y);
        return new Rect(x, y, w, h);
    }

    /** How many columns a list of {@code n} rows needs when each column holds at most {@code maxRows} rows (at least 1 row per column). */
    public static int columns(int n, int maxRows) {
        int per = Math.max(1, maxRows);
        return Math.max(1, (n + per - 1) / per);
    }

    /** Rows per column when {@code n} rows are split over {@code cols} columns. */
    public static int rowsPerColumn(int n, int cols) {
        return Math.max(1, (n + cols - 1) / cols);
    }

    private MenuGeom() {}
}
