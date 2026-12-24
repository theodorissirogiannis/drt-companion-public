package com.drtheory.companion.ui;

/**
 * The compact card of DR's "Repair Item" dialog, centred on the screen (pure): a header, the item (a 2x icon, its name, and
 * when it has durability a bar), the cost line, and the two buttons side by side directly under it.
 */
public record DialogCard(
        int x,
        int y,
        int w,
        int h,
        int headerY,
        int iconX,
        int iconY,
        int nameX,
        int nameY,
        int barX,
        int barY,
        int barW,
        int costY,
        int buttonY,
        int buttonW,
        int buttonH,
        int leftButtonX,
        int rightButtonX) {

    public static final int WIDTH = 200;
    public static final int PAD = 10;
    public static final int GAP = 6;
    public static final int BUTTON_H = 20;
    public static final int ICON = 32;

    /** Room a button keeps round its label, in px (both sides together). */
    public static final int LABEL_PAD = 12;

    /** The card for a screen of {@code sw} x {@code sh}; {@code bar}: the item has a durability bar to show. */
    public static DialogCard of(int sw, int sh, boolean bar) {
        return of(sw, sh, bar, 0, 0);
    }

    /**
     * As {@link #of(int, int, boolean)}, sized to its content: both buttons are at least {@code labelW} (the widest label) plus
     * {@link #LABEL_PAD} wide and the bar's text line ({@code barTextW} px) fits right of the icon, the card growing past
     * {@link #WIDTH} for it as far as the screen allows (a narrower screen shrinks the buttons).
     */
    public static DialogCard of(int sw, int sh, boolean bar, int labelW, int barTextW) {
        int nameOff = PAD + ICON + 8;
        int bwWant = Math.max((WIDTH - 2 * PAD - GAP) / 2, labelW + LABEL_PAD);
        int want = Math.max(Math.max(WIDTH, 2 * bwWant + 2 * PAD + GAP), bar ? nameOff + barTextW + PAD : 0);
        int w = Math.min(want, Math.max(120, sw - 16));
        int rowTop = 24;
        int rowH = ICON;
        int costY = rowTop + rowH + 8;
        int buttonY = costY + 9 + 8;
        int h = buttonY + BUTTON_H + PAD;
        int x = (sw - w) / 2;
        int y = Math.max(4, (sh - h) / 2);
        int bw = (w - 2 * PAD - GAP) / 2;
        int nameX = x + PAD + ICON + 8;
        return new DialogCard(
                x,
                y,
                w,
                h,
                y + 8,
                x + PAD,
                y + rowTop,
                nameX,
                y + rowTop + (bar ? 4 : 12),
                nameX,
                y + rowTop + 18,
                x + w - PAD - nameX,
                y + costY,
                y + buttonY,
                bw,
                BUTTON_H,
                x + PAD,
                x + PAD + bw + GAP);
    }
}
