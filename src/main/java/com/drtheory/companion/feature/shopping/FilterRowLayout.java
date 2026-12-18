package com.drtheory.companion.feature.shopping;

/**
 * The widths of the Shops tab's second filter row (pure): two drop-downs, the two level boxes, the four mark buttons and the Trades
 * button must fit the window's width. The buttons keep their full names while they fit; in a narrow window the marks shrink to their
 * letter and the drop-downs get narrower.
 *
 * @param ddW         width of the Kind and Seen drop-downs
 * @param levelW      width of one level box (its hint fits)
 * @param shortMarks  whether the mark buttons show only their letter
 * @param markW       width of each mark button, in {@link ShopMark} order
 */
record FilterRowLayout(int ddW, int levelW, boolean shortMarks, int[] markW) {

    static final int TRADES_W = 62, GAP = 4, SECTION_GAP = 8, MARK_GAP = 2, PAD = 10, SHORT_W = 22;
    private static final int[] DD_WIDTHS = {96, 80, 68};

    /** The sum of the row's widths for these parts. */
    private static int total(int dd, int levelW, int marksW) {
        return 2 * dd + GAP + SECTION_GAP + 2 * levelW + GAP + SECTION_GAP + marksW + GAP + TRADES_W;
    }

    /**
     * Plans the row for {@code inner} px of room. {@code levelTextW} is the width of the longest level hint, {@code markTextW} the width of
     * each mark's name.
     */
    static FilterRowLayout plan(int inner, int levelTextW, int[] markTextW) {
        int lw = levelTextW + 12;
        int n = markTextW.length;
        int[] full = new int[n], tiny = new int[n];
        int fullSum = (n - 1) * MARK_GAP, tinySum = (n - 1) * MARK_GAP;
        for (int i = 0; i < n; i++) {
            full[i] = markTextW[i] + PAD;
            tiny[i] = SHORT_W;
            fullSum += full[i];
            tinySum += tiny[i];
        }
        for (int dd : DD_WIDTHS)
            if (dd >= 80 && total(dd, lw, fullSum) <= inner) return new FilterRowLayout(dd, lw, false, full);
        for (int dd : DD_WIDTHS) if (total(dd, lw, tinySum) <= inner) return new FilterRowLayout(dd, lw, true, tiny);
        return new FilterRowLayout(DD_WIDTHS[DD_WIDTHS.length - 1], lw, true, tiny);
    }

    /** The width the whole row takes. */
    int width() {
        int sum = (markW.length - 1) * MARK_GAP;
        for (int w : markW) sum += w;
        return total(ddW, levelW, sum);
    }
}
