package com.drtheory.companion.ui;

/** Keeping a placed rectangle on the screen: pure integer math shared by the HUD layout and the layout editor. */
public final class Fit {

    /**
     * Shift (pixels, + = down) that keeps an element of screen height {@code height} whose top is at {@code top} on screen: down when its top is
     * above the screen (never above y=0), up only as far as the bottom needs but never past y=0. When it cannot fit, the top wins.
     */
    public static int fit(int top, int height, int guiHeight) {
        if (top < 0) return -top;
        int over = top + height - guiHeight;
        return over > 0 ? -Math.min(over, top) : 0;
    }

    /** Same as {@link #fit} along x. */
    public static int fitX(int left, int width, int guiWidth) {
        return fit(left, width, guiWidth);
    }

    /** The lowest / highest offset a drag may store so {@link #fit} never has to shift (no dead zone when dragging back). */
    public static int clampDy(int dy, int y, int height, int guiHeight) {
        int max = height <= guiHeight ? guiHeight - height - y : Integer.MAX_VALUE;
        return Math.max(-y, Math.min(max, dy));
    }

    /** {@link #clampDy} along x. */
    public static int clampDx(int dx, int x, int width, int guiWidth) {
        return clampDy(dx, x, width, guiWidth);
    }

    private Fit() {}
}
