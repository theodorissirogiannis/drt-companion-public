package com.drtheory.companion.feature.shopping.prices;

/**
 * Where the price of a flagged item is drawn on its slot (pure). It sits on the slot's top edge, left aligned, so the stack count the
 * game draws at the bottom right (and DR's own count) stays fully visible.
 */
public final class PriceLabel {

    /** Height of the label's backing, in px (the text is drawn at 0.6 scale). */
    static final int H = 6;

    /** The label's box {@code x, y, w, h} for the slot whose outline starts at ({@code sx}, {@code sy}) and a text {@code textW} px wide; never wider than the slot. */
    public static int[] rect(int sx, int sy, int textW) {
        int w = Math.min(textW, 16);
        return new int[] {sx + 1, sy + 1, w, H};
    }

    private PriceLabel() {}
}
