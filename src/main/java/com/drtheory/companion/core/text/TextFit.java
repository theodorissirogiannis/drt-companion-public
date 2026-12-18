package com.drtheory.companion.core.text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The one rule that keeps text inside its box (pure; the caller gives the width function, {@code font::width} in the game). Where the
 * layout has vertical room, {@link #wrap} splits the text into as many lines as it needs. Where it has none, {@link #trim} cuts it with
 * an ellipsis and says so ({@link Fitted#cut}), and the caller shows the full text in a tooltip on hover.
 */
public final class TextFit {

    private static final String ELLIPSIS = "…";

    /** A text cut to a width: {@code text} is what to draw, {@code cut} whether the full text needs a hover tooltip. */
    public record Fitted(String text, boolean cut) {}

    /**
     * The text as lines no wider than {@code maxWidth}, broken at spaces; a word wider than the box is broken inside it. An empty text
     * gives no lines.
     */
    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        int box = Math.max(1, maxWidth);
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ", -1)) {
            String joined = line.length() == 0 ? word : line + " " + word;
            if (width.applyAsInt(joined) <= box) {
                line.setLength(0);
                line.append(joined);
                continue;
            }
            if (line.length() > 0) lines.add(line.toString());
            line.setLength(0);
            String rest = word;
            while (width.applyAsInt(rest) > box && rest.length() > 1) {
                int n = longestPrefix(rest, box, width);
                lines.add(rest.substring(0, n));
                rest = rest.substring(n);
            }
            line.append(rest);
        }
        if (line.length() > 0 || lines.isEmpty()) lines.add(line.toString());
        return lines;
    }

    /** The text on one line no wider than {@code maxWidth}: unchanged when it fits, else cut and ended with an ellipsis. */
    public static Fitted trim(String text, int maxWidth, ToIntFunction<String> width) {
        if (text == null) return new Fitted("", false);
        if (width.applyAsInt(text) <= maxWidth) return new Fitted(text, false);
        int room = maxWidth - width.applyAsInt(ELLIPSIS);
        if (room <= 0) return new Fitted(ELLIPSIS, true);
        int n = longestPrefix(text, room, width);
        return new Fitted(text.substring(0, n).stripTrailing() + ELLIPSIS, true);
    }

    /** The most characters (at least one) of {@code s} whose width is within {@code maxWidth}. */
    private static int longestPrefix(String s, int maxWidth, ToIntFunction<String> width) {
        int n = 0;
        while (n < s.length() && width.applyAsInt(s.substring(0, n + 1)) <= maxWidth) n++;
        return Math.max(1, n);
    }

    private TextFit() {}
}
