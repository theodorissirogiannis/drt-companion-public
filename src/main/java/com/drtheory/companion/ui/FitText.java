package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.text.TextFit;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * The toolkit's one way to keep a single line of text inside its box: where a screen has no vertical room, the line is cut with an
 * ellipsis ({@link TextFit#trim}) instead of running past the box or being chopped silently. Where there is room, screens wrap
 * ({@link TextFit#wrap}) instead. A screen that knows the mouse position also shows the full text on hover ({@link #cutTip}).
 */
public final class FitText {

    /** {@code text} no wider than {@code maxPx} (the font's own width at scale 1), ended with an ellipsis when it was cut. */
    public static String cut(Font font, String text, int maxPx) {
        return TextFit.trim(text, maxPx, font::width).text();
    }

    /** As {@link #cut} for text drawn at {@code scale} (the panel text is 0.8): {@code maxPx} is in screen pixels. */
    public static String cut(Font font, String text, int maxPx, float scale) {
        return cut(font, text, (int) (maxPx / scale));
    }

    /** As {@link #cut(Font, String, int, float)}, measured by the painter. */
    public static String cut(Painter p, String text, int maxPx, float scale) {
        return TextFit.trim(text, (int) (maxPx / scale), s -> p.width(Component.literal(s)))
                .text();
    }

    /** The full text to show as a tooltip when {@code text} does not fit {@code maxPx}, else null. */
    public static String cutTip(Font font, String text, int maxPx) {
        return TextFit.trim(text, maxPx, font::width).cut() ? text : null;
    }

    private FitText() {}
}
