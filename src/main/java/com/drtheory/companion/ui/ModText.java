package com.drtheory.companion.ui;

import com.drtheory.companion.core.theme.TextTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

/**
 * The one way the mod draws its own text, so the theme reaches the colour codes in it: the neutral codes ({@code §f}, {@code §7},
 * {@code §8}, {@code §0}) take the theme's text colours and, on a light theme, every other colour is darkened to stay readable
 * (the rule is {@link TextTheme}). Text that is not the mod's (chat, DR's HUD text, item tooltips) is drawn with the graphics
 * object directly and stays as it is. Under DRT Classic these calls are the plain {@code g.text} calls.
 */
public final class ModText {

    private ModText() {}

    /** Draws {@code s} (legacy colour codes allowed) with the shadow default of {@code g.text}. */
    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int colour) {
        text(g, font, s, x, y, colour, true);
    }

    /** Draws {@code s} (legacy colour codes allowed). */
    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int colour, boolean shadow) {
        if (!TextTheme.active()) {
            g.text(font, s, x, y, colour, shadow);
        } else if (s != null) {
            g.text(font, themed(Language.getInstance().getVisualOrder(FormattedText.of(s))), x, y, colour, shadow);
        }
    }

    /** Draws {@code c} with the shadow default of {@code g.text}. */
    public static void text(GuiGraphicsExtractor g, Font font, Component c, int x, int y, int colour) {
        text(g, font, c, x, y, colour, true);
    }

    /** Draws {@code c}. */
    public static void text(GuiGraphicsExtractor g, Font font, Component c, int x, int y, int colour, boolean shadow) {
        if (!TextTheme.active()) {
            g.text(font, c, x, y, colour, shadow);
        } else {
            g.text(font, themed(c.getVisualOrderText()), x, y, colour, shadow);
        }
    }

    /** Draws {@code seq} with the shadow default of {@code g.text}. */
    public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence seq, int x, int y, int colour) {
        text(g, font, seq, x, y, colour, true);
    }

    /** Draws {@code seq}. */
    public static void text(
            GuiGraphicsExtractor g, Font font, FormattedCharSequence seq, int x, int y, int colour, boolean shadow) {
        g.text(font, TextTheme.active() ? themed(seq) : seq, x, y, colour, shadow);
    }

    /** {@code seq} with the colour of each run mapped by {@link TextTheme#map}; runs without a colour keep taking the draw's. */
    public static FormattedCharSequence themed(FormattedCharSequence seq) {
        return sink -> {
            Style[] last = new Style[2]; // the style seen, and what it became
            return seq.accept((index, style, cp) -> {
                if (style != last[0]) {
                    last[0] = style;
                    last[1] = style;
                    TextColor c = style.getColor();
                    if (c != null) {
                        int to = TextTheme.map(c.getValue());
                        if (to != (c.getValue() & 0xFFFFFF)) last[1] = style.withColor(to);
                    }
                }
                return sink.accept(index, last[1], cp);
            });
        };
    }
}
