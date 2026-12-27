package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.text.Strip;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Drawing helpers shared by the module panels beside DR's screens (Augment, Orbing): scaled text and percentages. */
public final class PanelDraw {

    /** The module panels' width, side padding and row height. */
    public static final int W = 196, PAD = 5, ROW = 11;

    /** Text scaled by {@code sc} with its top-left at (x, y). */
    public static void small(GuiGraphicsExtractor g, Font font, String s, int x, int y, float sc) {
        small(new GuiPainter(g, font), s, x, y, sc);
    }

    /** As {@link #small(GuiGraphicsExtractor, Font, String, int, int, float)} on a {@link Painter}. */
    public static void small(Painter p, String s, int x, int y, float sc) {
        p.pushScale(x, y, sc);
        p.text(Component.literal(s), x, y, CoreTokens.WHITE, true);
        p.popScale();
    }

    /** As {@link #fitLabel(GuiGraphicsExtractor, Font, String, int, int, int, float)} on a {@link Painter}. */
    public static void fitLabel(Painter p, String s, int x, int y, int maxW, float scale) {
        int tw = p.width(Component.literal(Strip.strip(s)));
        float sc = tw * scale > maxW ? Math.max(0.3F, maxW / (float) tw) : scale;
        small(p, s, x, y + (int) ((scale - sc) * 4), sc);
    }

    /** A label at {@code scale}, shrunk (down to 0.3) so it fits {@code maxW} px. */
    public static void fitLabel(GuiGraphicsExtractor g, Font font, String s, int x, int y, int maxW, float scale) {
        int tw = font.width(Strip.strip(s));
        float sc = tw * scale > maxW ? Math.max(0.3F, maxW / (float) tw) : scale;
        small(g, font, s, x, y + (int) ((scale - sc) * 4), sc);
    }

    /** A fraction as a percentage with two significant digits for small values: "42%", "3.2%", "0.011%". */
    public static String pct(double f) {
        double v = f * 100;
        if (v <= 0) return "0%";
        if (v >= 10) return String.format(Locale.ROOT, "%.0f%%", v);
        if (v >= 1) return String.format(Locale.ROOT, "%.1f%%", v);
        int dec = Math.min(6, 1 - (int) Math.floor(Math.log10(v)));
        return String.format(Locale.ROOT, "%." + dec + "f%%", v);
    }

    private PanelDraw() {}
}
