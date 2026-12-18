package com.drtheory.companion.feature.map.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The text under the minimap: up to four lines (alignment, region, sub-region, coordinates), each the same height and none wider than
 * the minimap's frame. A long name wraps onto an extra line instead of being cut; only when a single word cannot fit even then, the
 * whole caption drops to the smaller scale, and a word that still does not fit is broken across lines. A missing line is left out.
 * Pure: the text width is passed in ({@code Font::width} at scale 1).
 */
public final class MiniMapCaption {

    /** The text scale, and the smaller one used only when one word is wider than the frame. */
    public static final float SCALE = 0.75F, SMALL_SCALE = 0.55F;
    /** Height of every line (GUI pixels, after scaling) and the padding above and below the block of lines. */
    public static final int LINE_H = 8, PAD_V = 3;

    /** One line of text with its colour (RGB, no alpha). */
    public record Line(String text, int rgb) {}

    /** The wrapped lines, all drawn at {@code scale}. */
    public record Layout(List<Line> lines, float scale) {
        /** Height of the whole strip, padding included. */
        public int height() {
            return lines.isEmpty() ? 0 : lines.size() * LINE_H + 2 * PAD_V;
        }
    }

    /** The four lines in order; a null or blank text leaves its line out. */
    public static List<Line> lines(
            String alignment,
            int alignmentRgb,
            String region,
            String subRegion,
            String coords,
            int textRgb,
            int mutedRgb) {
        List<Line> out = new ArrayList<>(4);
        add(out, alignment, alignmentRgb);
        add(out, region, textRgb);
        add(out, subRegion, textRgb);
        add(out, coords, mutedRgb);
        return out;
    }

    private static void add(List<Line> out, String text, int rgb) {
        if (text != null && !text.isBlank()) out.add(new Line(text.strip(), rgb));
    }

    /**
     * Wraps every line to {@code innerWidth} GUI pixels (the frame's width less its padding). {@code width} measures text at scale 1.
     */
    public static Layout layout(List<Line> in, int innerWidth, ToIntFunction<String> width) {
        Layout big = tryScale(in, innerWidth, width, SCALE, false);
        if (big != null) return big;
        return tryScale(in, innerWidth, width, SMALL_SCALE, true);
    }

    private static Layout tryScale(
            List<Line> in, int innerWidth, ToIntFunction<String> width, float scale, boolean breakWords) {
        int max = Math.max(1, (int) (innerWidth / scale));
        List<Line> out = new ArrayList<>();
        for (Line l : in) {
            List<String> parts = wrap(l.text(), max, width, breakWords);
            if (parts == null) return null;
            for (String p : parts) out.add(new Line(p, l.rgb()));
        }
        return new Layout(List.copyOf(out), scale);
    }

    /**
     * Greedy word wrap. Returns null when a single word is wider than {@code max} and {@code breakWords} is off; with it on, such a word
     * is broken at the last character that fits.
     */
    static List<String> wrap(String text, int max, ToIntFunction<String> width, boolean breakWords) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (width.applyAsInt(word) > max) {
                if (!breakWords) return null;
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                String rest = word;
                while (width.applyAsInt(rest) > max) {
                    int n = 1;
                    while (n < rest.length() && width.applyAsInt(rest.substring(0, n + 1)) <= max) n++;
                    out.add(rest.substring(0, n));
                    rest = rest.substring(n);
                }
                cur.append(rest);
                continue;
            }
            String joined = cur.length() == 0 ? word : cur + " " + word;
            if (width.applyAsInt(joined) <= max) {
                cur.setLength(0);
                cur.append(joined);
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private MiniMapCaption() {}
}
