package com.drtheory.companion.feature.map;

/**
 * The maths of a two-handle slider over {@code n} discrete steps drawn on a track {@code x0 .. x0 + w}: where a step sits, which step
 * a mouse x is nearest, which handle a press grabs and how a drag moves it (the handles never cross; they may meet, which selects one
 * value). Apart from the drawing so it is tested. Pure.
 */
public final class RangeSlider {

    public static final int LOW = 0, HIGH = 1;

    /** The x of the centre of step {@code i} of {@code n}. */
    public static double stepX(double x0, double w, int n, int i) {
        return n <= 1 ? x0 : x0 + w * i / (n - 1);
    }

    /** The step nearest to {@code x}, clamped to {@code 0 .. n-1}. */
    public static int stepAt(double x0, double w, int n, double x) {
        if (n <= 1 || w <= 0) return 0;
        int i = (int) Math.round((x - x0) / w * (n - 1));
        return Math.max(0, Math.min(n - 1, i));
    }

    /**
     * The handle a press at {@code x} grabs: the nearer one; when both are at the same step, the low one if the press is left of it,
     * else the high one (so two handles that met can be pulled apart either way).
     */
    public static int grab(double x0, double w, int n, int lo, int hi, double x) {
        double dl = Math.abs(x - stepX(x0, w, n, lo)), dh = Math.abs(x - stepX(x0, w, n, hi));
        if (dl < dh) return LOW;
        if (dh < dl) return HIGH;
        return x < stepX(x0, w, n, lo) ? LOW : HIGH;
    }

    /** The new {@code {lo, hi}} after dragging {@code handle} to the step at {@code x}: that handle is stopped by the other one. */
    public static int[] drag(double x0, double w, int n, int lo, int hi, int handle, double x) {
        int s = stepAt(x0, w, n, x);
        return handle == LOW ? new int[] {Math.min(s, hi), hi} : new int[] {lo, Math.max(s, lo)};
    }

    private RangeSlider() {}
}
