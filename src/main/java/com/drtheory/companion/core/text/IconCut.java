package com.drtheory.companion.core.text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The icon of one of DR's icon tabs without its button (pure). A tab's bitmap cell is fully opaque: a dark ring, a light
 * highlight, a grained fill (some 38 colours, the same pattern in every tab of one state) and the icon on top.
 * {@link #cut(int, int, int[], int[])} keeps only the icon: the pixels that differ from the {@link #background} of the tabs of the
 * same state, plus the pixels the icon closes round (two or more kept 4-neighbours), so the mod's own button shows around it.
 * {@link #cut(int, int, int[])} (one flat fill colour) is the fallback when no other tab is known.
 */
public final class IconCut {

    /** Glyph px of the frame's dark ring plus the light highlight, cleared on every side of the cell. */
    public static final int RING = 2;

    private IconCut() {}

    /**
     * The fill colour of a {@code w} x {@code h} cell: the most common colour of the pixels at least {@link #RING} px from its
     * edge (the first one met on a tie); 0 when the cell has no such pixel.
     */
    public static int fill(int w, int h, int[] argb) {
        Map<Integer, Integer> count = new HashMap<>();
        int best = 0, bestN = 0;
        for (int y = RING; y < h - RING; y++)
            for (int x = RING; x < w - RING; x++) {
                int c = argb[y * w + x];
                int n = count.merge(c, 1, Integer::sum);
                if (n > bestN) {
                    best = c;
                    bestN = n;
                }
            }
        return best;
    }

    /** {@code argb} (row by row) with the ring and every pixel of the {@link #fill} colour made clear (0); a copy. */
    public static int[] cut(int w, int h, int[] argb) {
        int fill = fill(w, h, argb);
        int[] out = new int[w * h];
        for (int y = RING; y < h - RING; y++)
            for (int x = RING; x < w - RING; x++) {
                int c = argb[y * w + x];
                out[y * w + x] = c == fill ? 0 : c;
            }
        return out;
    }

    /**
     * The background the tabs {@code cells} (each {@code w} x {@code h}, row by row) share: per pixel, the colour most of them
     * have there (the first met on a tie). The icons differ in a few pixels each, so the button's ring, highlight and grain win.
     */
    public static int[] background(int w, int h, List<int[]> cells) {
        int[] out = new int[w * h];
        for (int i = 0; i < out.length; i++) {
            Map<Integer, Integer> count = new HashMap<>();
            int best = 0, bestN = 0;
            for (int[] c : cells) {
                int n = count.merge(c[i], 1, Integer::sum);
                if (n > bestN) {
                    best = c[i];
                    bestN = n;
                }
            }
            out[i] = best;
        }
        return out;
    }

    /**
     * {@code argb} with every pixel equal to {@code background} made clear (0), except the pixels the icon closes round (inside the
     * ring, with at least two 4-neighbours that differ from the background); the ring itself is always clear. A copy.
     */
    public static int[] cut(int w, int h, int[] argb, int[] background) {
        boolean[] differs = new boolean[w * h];
        for (int i = 0; i < differs.length; i++) differs[i] = argb[i] != background[i];
        int[] out = new int[w * h];
        for (int y = RING; y < h - RING; y++)
            for (int x = RING; x < w - RING; x++) {
                int i = y * w + x;
                int around = (differs[i - 1] ? 1 : 0)
                        + (differs[i + 1] ? 1 : 0)
                        + (differs[i - w] ? 1 : 0)
                        + (differs[i + w] ? 1 : 0);
                if (differs[i] || around >= 2) out[i] = argb[i];
            }
        return out;
    }

    /**
     * The icon of a tab from its two states: DR draws the same icon on the normal and on the open button, whose fills differ, so
     * the pixels {@code argb} and {@code other} (the same glyph in its other state) share are the icon and every other one is
     * the button. The ring is always clear. A copy.
     */
    public static int[] pair(int w, int h, int[] argb, int[] other) {
        int[] out = new int[w * h];
        for (int y = RING; y < h - RING; y++)
            for (int x = RING; x < w - RING; x++) {
                int i = y * w + x;
                if (argb[i] == other[i]) out[i] = argb[i];
            }
        return out;
    }
}
