package com.drtheory.companion.core.text;

import org.jspecify.annotations.Nullable;

/**
 * Where the parts of a compact dialog card go: the title, the body (text and input), an optional row of quick-amount buttons and the
 * action buttons, stacked close together and centred on the screen. Pure.
 */
public final class DialogStack {

    /** Room between the title and the body. */
    public static final int TITLE_GAP = 5;
    /** Room between the body and the row under it (the presets, else the buttons). */
    public static final int BODY_GAP = 6;
    /** Room between the presets and the buttons. */
    public static final int ROW_GAP = 6;
    /** Room the card's frame needs on each side of its content (the frame's padding and its edge). */
    public static final int FRAME = 10;

    /** Room between the content and the frame's edge. */
    public static final int PAD = 8;
    /** The least width of the text input, so it is usable when the text is short. */
    public static final int INPUT_MIN = 120;
    /** The widest the text input gets, however wide the card is. */
    public static final int INPUT_MAX = 200;

    /** The width of the input in a card whose inside is {@code inner} wide. */
    public static int inputWidth(int inner) {
        return Math.max(INPUT_MIN, Math.min(INPUT_MAX, inner));
    }

    /** The width the card's content needs: the widest of the given TEXT widths (never a widget's own width). */
    public static int contentWidth(int... textWidths) {
        int w = 0;
        for (int t : textWidths) w = Math.max(w, t);
        return w;
    }

    /** The card's width: the widest content line plus the padding, kept on the screen. */
    public static int cardWidth(int screenW, int contentW) {
        return Math.min(screenW - 2 * FRAME, Math.max(contentW, INPUT_MIN) + 2 * PAD);
    }

    /** The top edge of each part, and the card's edges. {@code presetsY} is -1 without presets. */
    public record Rows(int titleY, int bodyY, int presetsY, int buttonsY, int top, int bottom) {}

    private DialogStack() {}

    /**
     * How far the footer moves up so it sits {@code gap} px under the content ({@code contentBottom}, the lowest edge of what the
     * body really draws): 0 when it is not lower than that already.
     */
    public static int pullUp(int footerTop, int contentBottom, int gap) {
        return Math.max(0, footerTop - (contentBottom + gap));
    }

    /** The rows of a card that fits {@code screenH} with its frame, centred vertically; null when it does not fit. */
    public static @Nullable Rows layout(int screenH, int titleH, int bodyH, int presetsH, int buttonsH) {
        boolean presets = presetsH > 0;
        int total = titleH + TITLE_GAP + bodyH + (presets ? BODY_GAP + presetsH + ROW_GAP : BODY_GAP + 2) + buttonsH;
        if (total + 2 * FRAME > screenH) return null;
        int top = (screenH - total) / 2;
        int body = top + titleH + TITLE_GAP;
        int presetsY = presets ? body + bodyH + BODY_GAP : -1;
        int buttons = presets ? presetsY + presetsH + ROW_GAP : body + bodyH + BODY_GAP + 2;
        return new Rows(top, body, presetsY, buttons, top, buttons + buttonsH);
    }
}
