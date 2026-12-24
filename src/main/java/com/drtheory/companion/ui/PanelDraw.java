package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Strip;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Drawing helpers shared by the module panels beside DR's screens (Augment, Orbing): scaled text, radios, buttons, percentages. */
public final class PanelDraw {

    /** The module panels' width, side padding and row height. */
    public static final int W = 196, PAD = 5, ROW = 11;

    /** Collects a clickable area of a panel frame ({@code key} says what it does). */
    public interface Hits {
        void add(int x, int y, int w, int h, String key);
    }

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

    /** A radio: a ring in the given colour, filled when selected. */
    public static void radio(GuiGraphicsExtractor g, int x, int y, int colour, boolean on, boolean hover) {
        g.fill(x, y, x + 9, y + 9, hover ? CoreTokens.WHITE.argb() : colour);
        g.fill(x + 1, y + 1, x + 8, y + 8, CoreTokens.FIELD.argb());
        if (on) g.fill(x + 2, y + 2, x + 7, y + 7, colour);
    }

    public static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, String label, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + 11;
        g.fill(x, y, x + w, y + 11, hov ? CoreTokens.CHIP_HOVER.argb() : CoreTokens.CHIP.argb());
        g.fill(x, y + 10, x + w, y + 11, CoreTokens.SCRIM_38.argb());
        int tw = (int) Math.ceil(font.width(Strip.strip(label)) * 0.75F);
        small(g, font, label, x + (w - tw) / 2, y + 2, 0.75F);
    }

    /** A toggle chip (filters of the Shopping editor): lit when {@code on}, hover-highlighted; the label is centred at 0.7 scale. */
    public static void chip(
            GuiGraphicsExtractor g, Font font, int x, int y, int w, String label, boolean on, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + 11;
        g.fill(
                x,
                y,
                x + w,
                y + 11,
                on ? CoreTokens.ROW.argb() : hov ? CoreTokens.HOVER_STRONG.argb() : CoreTokens.CHIP_IDLE.argb());
        if (on) g.fill(x, y + 10, x + w, y + 11, CoreTokens.ACCENT.argb());
        int tw = (int) Math.ceil(font.width(Strip.strip(label)) * 0.7F);
        small(g, font, (on ? "§f" : "§7") + label, x + Math.max(1, (w - tw) / 2), y + 2, 0.7F);
    }

    /** A fraction as a percentage with two significant digits for small values: "42%", "3.2%", "0.011%". */
    public static String pct(double f) {
        double v = f * 100;
        if (v <= 0) return "0%";
        if (v >= 10) return String.format("%.0f%%", v);
        if (v >= 1) return String.format("%.1f%%", v);
        int dec = Math.min(6, 1 - (int) Math.floor(Math.log10(v)));
        return String.format("%." + dec + "f%%", v);
    }

    /** The panel's background, accent bar, title and the status text (fitted left of {@code reserve} px kept free on the right). */
    public static void header(
            GuiGraphicsExtractor g, Font font, int x, int y, int h, String title, String status, int reserve) {
        g.fill(x, y, x + W, y + h, CoreTokens.BG.argb());
        g.fill(x, y, x + 2, y + h, CoreTokens.ACCENT.argb());
        ModText.text(g, font, "§l" + title, x + PAD + 2, y + 5, CoreTokens.WHITE.argb(), true);
        int sw = Math.min((int) Math.ceil(font.width(Strip.strip(status)) * 0.75F), W - 2 * PAD - 56 - reserve);
        fitLabel(g, font, status, x + W - PAD - reserve - sw, y + 6, sw, 0.75F);
    }

    /** A "label  [-] value [+]" row; the buttons sit at x + W - PAD - 118 (+0 / +50). {@code dim} greys the buttons and the value. */
    public static void stepper(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int mx,
            int my,
            Hits hits,
            String label,
            String value,
            boolean dim,
            String minusKey,
            String plusKey) {
        small(g, font, "§7" + label, x + PAD + 2, y + 2, 0.75F);
        int bx = x + W - PAD - 118;
        button(g, font, bx, y, 14, dim ? "§8-" : "-", mx, my);
        hits.add(bx, y, 14, 11, minusKey);
        String plain = Strip.strip(value);
        small(
                g,
                font,
                (dim ? "§8§m" : "§e") + plain,
                bx + 14 + (36 - (int) (font.width(plain) * 0.75F)) / 2,
                y + 2,
                0.75F);
        button(g, font, bx + 50, y, 14, dim ? "§8+" : "+", mx, my);
        hits.add(bx + 50, y, 14, 11, plusKey);
    }

    /** A "label  [input]" row at the stepper's position: the integer box shows {@code value} unless it is being typed in, greyed when not {@code editable}. */
    public static void intRow(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int mx,
            int my,
            String label,
            IntField f,
            int value,
            boolean editable) {
        small(g, font, (editable ? "§7" : "§8") + label, x + PAD + 2, y + 2, 0.75F);
        f.place(x + W - PAD - 118, y, 64, 11, true, editable);
        f.show(value);
        f.render(g, mx, my);
    }

    /** The "No cap" toggle right of a stepper row. */
    public static void noCap(GuiGraphicsExtractor g, Font font, int x, int y, int mx, int my, Hits hits, boolean on) {
        int bx = x + W - PAD - 118 + 68;
        button(
                g,
                font,
                bx,
                y,
                50,
                on ? Lang.get("drtcompanion.panelDraw.noCap") : Lang.get("drtcompanion.panelDraw.noCap2"),
                mx,
                my);
        hits.add(bx, y, 50, 11, "nocap");
    }

    /** The rule-set tabs "Set 1" … "Set N" (a dot when a set has targets; green for the set now met, {@code metNow}). */
    public static void setTabs(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int mx,
            int my,
            Hits hits,
            int active,
            int metNow,
            boolean[] hasTargets) {
        int sets = hasTargets.length, tw = (W - 2 * PAD - 4 * 2) / sets;
        for (int i = 0; i < sets; i++) {
            int tx0 = x + PAD + i * (tw + 2);
            boolean sel = i == active, hov = mx >= tx0 && mx < tx0 + tw && my >= y && my < y + 11;
            g.fill(
                    tx0,
                    y,
                    tx0 + tw,
                    y + 11,
                    sel ? CoreTokens.ROW.argb() : hov ? CoreTokens.HOVER_STRONG.argb() : CoreTokens.CHIP_IDLE.argb());
            if (sel) g.fill(tx0, y + 10, tx0 + tw, y + 11, CoreTokens.ACCENT.argb());
            String lbl = (i == metNow ? "§a" : sel ? "§f" : "§7")
                    + Lang.get("drtcompanion.panelDraw.set")
                    + (i + 1)
                    + (hasTargets[i] ? " §b•" : "");
            int lw = (int) Math.ceil(font.width(Strip.strip(lbl)) * 0.75F);
            small(g, font, lbl, tx0 + (tw - lw) / 2, y + 2, 0.75F);
            hits.add(tx0, y, tw, 11, "set:" + i);
        }
    }

    /** The mandatory toggle of a row: a plain box, filled red when this roll must happen. */
    public static void mustBox(GuiGraphicsExtractor g, int tx, int y, boolean must, boolean hover) {
        g.fill(
                tx,
                y + 1,
                tx + 9,
                y + 10,
                must ? CoreTokens.RED_STRONG.argb() : hover ? CoreTokens.MUTED.argb() : CoreTokens.OFF.argb());
        g.fill(tx + 1, y + 2, tx + 8, y + 9, must ? CoreTokens.RED_STRONG.argb() : CoreTokens.FIELD.argb());
    }

    /** The two small hint lines under the rows (rules of a set), then {@code extra} when not null; returns the y below. */
    public static int ruleHints(GuiGraphicsExtractor g, Font font, int x, int y, String extra) {
        // Readable size: two short lines at 0.7 in light grey instead of one long line at 0.55 in dark grey.
        fitLabel(g, font, Lang.get("drtcompanion.panelDraw.aSetIsMet"), x + PAD + 2, y + 2, W - 2 * PAD - 4, 0.7F);
        y += 8;
        fitLabel(g, font, Lang.get("drtcompanion.panelDraw.plusOneOfIts"), x + PAD + 2, y + 2, W - 2 * PAD - 4, 0.7F);
        y += 8;
        fitLabel(
                g, font, Lang.get("drtcompanion.panelDraw.theRunStopsWhen"), x + PAD + 2, y + 2, W - 2 * PAD - 4, 0.7F);
        y += 8;
        if (extra != null) {
            fitLabel(g, font, extra.replace("§8", "§7"), x + PAD + 2, y + 2, W - 2 * PAD - 4, 0.7F);
            y += 8;
        }
        return y + 2;
    }

    /** The "once" and "run" buttons side by side; returns the y below. */
    public static int actionRow(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int mx,
            int my,
            Hits hits,
            String onceLabel,
            boolean running) {
        int hw = (W - 2 * PAD - 4) / 2;
        button(g, font, x + PAD, y, hw, running ? "§8" + onceLabel : onceLabel, mx, my);
        hits.add(x + PAD, y, hw, 13, "once");
        button(
                g,
                font,
                x + PAD + hw + 4,
                y,
                hw,
                running ? Lang.get("drtcompanion.panelDraw.stop") : Lang.get("drtcompanion.panelDraw.start"),
                mx,
                my);
        hits.add(x + PAD + hw + 4, y, hw, 13, "run");
        return y + 17;
    }

    /** The log lines (newest first), one per 10 px at 0.75 (readable); returns the y below. */
    public static int log(GuiGraphicsExtractor g, Font font, int x, int y, Iterable<String> lines) {
        for (String l : lines) {
            small(g, font, FitText.cut(font, l, (int) ((W - 12) / 0.75F)), x + PAD + 2, y, 0.75F);
            y += 10;
        }
        return y;
    }

    private PanelDraw() {}
}
