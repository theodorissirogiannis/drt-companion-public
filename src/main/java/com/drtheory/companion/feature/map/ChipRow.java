package com.drtheory.companion.feature.map;

/**
 * Widths for a row of chips in a limited space (the big map's bottom bar). Pure: the caller measures the text.
 * Rule: every chip keeps its natural width when the row fits; otherwise the widest chip that is allowed to shrink gives up a pixel at a time (down to its
 * own minimum, the label is then cut with an ellipsis) until the row fits. A row that does not fit even then is the caller's cue to wrap to two rows.
 */
public final class ChipRow {

    /**
     * @param natural   each chip's natural width
     * @param min       each chip's smallest width (equal to natural for a chip that never shrinks)
     * @param gaps      total space between the chips
     * @param available width of the row
     * @return the chips' widths, or null when the row does not fit even at the minimums
     */
    public static int[] fit(int[] natural, int[] min, int gaps, int available) {
        int[] w = natural.clone();
        int total = gaps;
        for (int x : w) total += x;
        while (total > available) {
            int best = -1;
            for (int i = 0; i < w.length; i++) if (w[i] > min[i] && (best < 0 || w[i] > w[best])) best = i;
            if (best < 0) return null;
            w[best]--;
            total--;
        }
        return w;
    }

    private ChipRow() {}
}
