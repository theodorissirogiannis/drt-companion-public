package com.drtheory.companion.ui;

/** The window of a DRT screen: as wide as the screen allows up to {@code maxW}, 340 px at most tall, centred (pure). */
public record PanelFrame(int px, int py, int pw, int ph) {

    public static final int MAX_H = 340;

    public static PanelFrame of(int screenW, int screenH, int maxW) {
        int pw = Math.min(screenW - 20, maxW);
        int ph = Math.min(screenH - 20, MAX_H);
        return new PanelFrame((screenW - pw) / 2, (screenH - ph) / 2, pw, ph);
    }
}
