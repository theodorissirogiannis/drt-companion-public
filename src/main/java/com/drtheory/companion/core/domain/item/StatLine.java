package com.drtheory.companion.core.domain.item;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading a stat lore line like {@code DMG: +186 - 192 (179-187, 187-196)} (pure): the stat name, the parenthesised range,
 * and the parts of a range. A thousands comma ({@code 1,200-1,500}) is not a part separator.
 */
public final class StatLine {

    /** A number as the lore prints it: digits, thousands commas, a decimal part. */
    private static final String NUM = "\\d[\\d,]*(?:\\.\\d+)?";

    private static final Pattern BRACKET = Pattern.compile("\\(([^()]*)\\)\\s*$");
    private static final Pattern PART = Pattern.compile("(" + NUM + ")(?:\\s*-\\s*(" + NUM + "))?");
    /** The last parenthesis that starts with a digit; "(+5)" style suffixes belong to the value. */
    private static final Pattern RANGE = Pattern.compile("\\((\\d[^()]*)\\)");
    /** A comma that separates parts: followed by a space, or not followed by exactly three digits (a thousands group). */
    private static final Pattern SEPARATOR = Pattern.compile(",\\s+|,(?!\\d{3}(?!\\d))");

    private StatLine() {}

    /** A lore body split into its value text and its range text; the range is "" without one. */
    public record Split(String value, String range) {}

    /** The stat name of a lore line ("DMG" of "DMG: +186 - 192 (179-187, 187-196)"), "" without a colon. */
    public static String statOf(String line) {
        int c = line.indexOf(':');
        return c < 0 ? "" : line.substring(0, c).trim();
    }

    /** The parts of a range text: "17-18, 19-20" gives two, "1,200-1,500" one. */
    public static String[] parts(String range) {
        return SEPARATOR.split(range);
    }

    /** The value text and the range of a line body: the range is the last parenthesis that starts with a digit. */
    public static Split splitRange(String body) {
        Matcher rm = RANGE.matcher(body);
        int from = -1, to = -1;
        String found = "";
        while (rm.find()) {
            from = rm.start();
            to = rm.end();
            found = rm.group(1);
        }
        if (from < 0) return new Split(body.trim(), "");
        return new Split((body.substring(0, from) + body.substring(to)).trim(), found);
    }

    /** The brackets in a lore line's closing parentheses, one [min, max] per part (a lone number is [v, v]); null without any. */
    public static double[][] brackets(String line) {
        Matcher m = BRACKET.matcher(line);
        if (!m.find()) return null;
        List<double[]> out = new ArrayList<>();
        for (String part : parts(m.group(1))) {
            Matcher pm = PART.matcher(part);
            if (!pm.find()) return null;
            double lo = num(pm.group(1));
            out.add(new double[] {lo, pm.group(2) == null ? lo : num(pm.group(2))});
        }
        return out.isEmpty() ? null : out.toArray(new double[0][]);
    }

    /** A printed number without its thousands commas. */
    static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }
}
