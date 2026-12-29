package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.text.TextFit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wraps a side-panel text row between words onto as many lines as it needs (pure; the caller gives the width function).
 * A numbered row ("§f2. §7text") keeps its number on the first line and indents the continuation lines under the text; every
 * continuation line starts with the colour the text had.
 */
public final class RowWrap {

    private static final Pattern NUMBER = Pattern.compile("^(§f\\d+\\. )((?:§.)?)");
    private static final Pattern COLOUR = Pattern.compile("^((?:§.)*)");

    private RowWrap() {}

    /** The lines of {@code row}; the row itself when it fits. Width counts formatting codes as zero, like the font. */
    public static List<String> wrap(String row, int maxWidth, ToIntFunction<String> width) {
        if (width.applyAsInt(row) <= maxWidth) return List.of(row);
        String head = "", colour, body;
        Matcher n = NUMBER.matcher(row);
        if (n.find()) {
            head = n.group(1);
            colour = n.group(2);
            body = row.substring(n.end());
        } else {
            Matcher c = COLOUR.matcher(row);
            c.find();
            colour = c.group(1);
            body = row.substring(c.end());
        }
        String indent = head.isEmpty() ? "" : spaces(width.applyAsInt(head), width);
        int room = Math.max(1, maxWidth - width.applyAsInt(indent));
        List<String> out = new ArrayList<>();
        for (String piece : TextFit.wrap(body, room, width)) {
            out.add((out.isEmpty() ? head : indent) + colour + piece);
        }
        return out;
    }

    private static String spaces(int px, ToIntFunction<String> width) {
        int one = Math.max(1, width.applyAsInt(" "));
        return " ".repeat(Math.max(1, (px + one - 1) / one));
    }
}
