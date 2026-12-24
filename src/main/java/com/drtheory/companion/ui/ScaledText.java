package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Scaled text for the compact panels: text drawn a little smaller than the default font, item icons at any scale,
 * word wrap that keeps colour codes, and short number formatting. The text rules in force (scale, row height, label
 * and muted colours, shadow) are set by {@link #use} and put back by {@link #reset()}; everything else keeps the
 * defaults.
 */
public final class ScaledText {

    /** Cell text scale: one or two letters narrower than the default font so long labels fit a half cell. */
    public static final float TEXT = 0.8F;

    public static final int ROW = 11;

    private static float curText = TEXT;
    private static int curRow = ROW, curLabel = CoreTokens.MUTED.argb(), curMuted = CoreTokens.FAINT.argb();
    private static boolean curShadow = false;

    /** Sets the rules for the following draws; call {@link #reset()} when done. */
    public static void use(float text, int row, int label, int muted, boolean shadow) {
        curText = text;
        curRow = row;
        curLabel = label;
        curMuted = muted;
        curShadow = shadow;
    }

    public static void reset() {
        use(TEXT, ROW, CoreTokens.MUTED.argb(), CoreTokens.FAINT.argb(), false);
    }

    /** The cell text scale in force. */
    public static float textScale() {
        return curText;
    }

    /** The row height in force. */
    public static int row() {
        return curRow;
    }

    /** The label colour in force. */
    public static int label() {
        return curLabel;
    }

    /** The muted (section title) colour in force. */
    public static int muted() {
        return curMuted;
    }

    /** Whether labels get a shadow. */
    public static boolean shadow() {
        return curShadow;
    }

    /** Width of s at the cell text scale. */
    public static int width(Font fr, String s) {
        return (int) Math.ceil(fr.width(s) * curText);
    }

    public static void text(GuiGraphicsExtractor g, Font fr, String s, int x, int y, int color, boolean shadow) {
        scaled(g, fr, s, x, y, color, shadow, true);
    }

    /** As {@link #text} for text that is not the mod's (DR's chat lines): its colours are not themed. */
    public static void rawText(GuiGraphicsExtractor g, Font fr, String s, int x, int y, int color, boolean shadow) {
        scaled(g, fr, s, x, y, color, shadow, false);
    }

    private static void scaled(
            GuiGraphicsExtractor g, Font fr, String s, int x, int y, int color, boolean shadow, boolean themed) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(curText, curText);
        g.pose().translate(-x, -y);
        if (themed) ModText.text(g, fr, Component.literal(s), x, y, color, shadow);
        else g.text(fr, Component.literal(s), x, y, color, shadow);
        g.pose().popMatrix();
    }

    public static void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float s) {
        icon(new GuiPainter(g, Minecraft.getInstance().font), stack, x, y, s);
    }

    /** Width of s at the cell text scale, measured by the painter. */
    public static int width(Painter p, String s) {
        return (int) Math.ceil(p.width(Component.literal(s)) * curText);
    }

    /** As {@link #text(GuiGraphicsExtractor, Font, String, int, int, int, boolean)} on a {@link Painter}; {@code s} may hold section-sign codes. */
    public static void text(Painter p, String s, int x, int y, ColourToken color, boolean shadow) {
        p.pushScale(x, y, curText);
        p.text(Component.literal(s), x, y, color, shadow);
        p.popScale();
    }

    /** The stack at scale {@code s} (1 is 16 px), its corner at the point. */
    public static void icon(Painter p, ItemStack stack, int x, int y, float s) {
        if (stack == null || stack.isEmpty()) return;
        p.pushScale(x, y, s);
        p.stack(stack, x, y);
        p.popScale();
    }

    /**
     * Word-wrap a §-coded string to maxWidth pixels (unscaled font width), carrying the active colour / format codes
     * onto continuation lines.
     */
    public static List<String> wrap(Font fr, String s, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) {
            out.add("");
            return out;
        }
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && fr.width(candidate) > maxWidth) {
                out.add(line.toString());
                line = new StringBuilder(activeCodes(line.toString())).append(word);
            } else {
                line = new StringBuilder(candidate);
            }
            while (fr.width(line.toString()) > maxWidth && line.length() > 1) {
                // a single word longer than the line: hard-cut it
                String cut = fr.plainSubstrByWidth(line.toString(), maxWidth);
                if (cut.isEmpty()) break;
                out.add(cut);
                line = new StringBuilder(activeCodes(cut)).append(line.substring(cut.length()));
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** The colour + format codes in effect at the end of s (a colour code resets formats, §r resets all). */
    static String activeCodes(String s) {
        String color = "";
        StringBuilder fmt = new StringBuilder();
        for (int i = 0; i + 1 < s.length(); i++) {
            if (s.charAt(i) != '§') continue;
            char c = Character.toLowerCase(s.charAt(i + 1));
            if ("0123456789abcdef".indexOf(c) >= 0) {
                color = "§" + c;
                fmt.setLength(0);
            } else if (c == 'r') {
                color = "";
                fmt.setLength(0);
            } else if ("klmno".indexOf(c) >= 0) fmt.append('§').append(c);
        }
        return color + fmt;
    }

    /** Short form of a count: 950, 1.2k, 12k, 3.4m. */
    public static String compact(double v) {
        if (v >= 1_000_000) return trim(v / 1_000_000) + "m";
        if (v >= 10_000) return Math.round(v / 1000) + "k";
        if (v >= 1_000) return trim(v / 1000) + "k";
        return String.valueOf(Math.round(v));
    }

    private static String trim(double v) {
        String s = String.format("%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private ScaledText() {}
}
