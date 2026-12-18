package com.drtheory.companion.core.domain;

/**
 * The screen rectangle vanilla's chat fills, from the options that size it. Vanilla draws the chat in a pose scaled by the chat scale, with the
 * width in unscaled pixels ({@code ceil(width / scale)} scaled px, so the width on screen does not change with the scale), a background that
 * reaches 4 scaled px past each side of the text, and one {@code floor(9 * (lineSpacing + 1))} px row per line (scaled), bottom-anchored 40 px
 * above the bottom of the screen.
 */
public final class ChatBox {

    private ChatBox() {}

    /** Gap between the chat's bottom and the bottom of the screen. */
    public static final int BOTTOM = 40;

    /** A screen rectangle. */
    public record Box(int x, int y, int w, int h) {}

    /**
     * @param guiHeight the scaled GUI height
     * @param scale the chat scale option (0.0 to 1.0 in the options, 1.0 = 100 %)
     * @param widthPx the chat width in unscaled pixels ({@code ChatComponent.getWidth(option)})
     * @param lines the lines a page shows ({@code getLinesPerPage()})
     * @param lineSpacing the chat line spacing option (0.0 to 1.0)
     */
    public static Box of(int guiHeight, double scale, int widthPx, int lines, double lineSpacing) {
        double s = Math.max(0.01, scale);
        int rowPx = (int) (9.0 * (lineSpacing + 1.0));
        int textW = (int) Math.ceil(widthPx / s);
        int w = (int) Math.ceil((textW + 8) * s);
        int h = (int) Math.ceil(lines * rowPx * s);
        return new Box((int) Math.floor(-4 * s), guiHeight - BOTTOM - h, w, h);
    }
}
