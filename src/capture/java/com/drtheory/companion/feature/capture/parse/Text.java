package com.drtheory.companion.feature.capture.parse;

import java.util.Locale;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small readers of server wording shared by the rule tables. */
public final class Text {

    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern TRAILING_RESET = Pattern.compile("\u00a7r$");
    private static final Pattern LEVEL_TAG = Pattern.compile("\\[Lv\\.? ?(\\d+)\\]");

    private Text() {}

    /** The wording of a line with its numbers replaced by {@code #}: two lines of one wording have the same shape. */
    public static String shape(String clean) {
        return DIGITS.matcher(clean).replaceAll("#");
    }

    /** True when the raw text has no colour or format code except resets (an area popup is a plain white title). */
    public static boolean isPlain(String raw) {
        return !TRAILING_RESET
                .matcher(raw)
                .replaceAll("")
                .replace("\u00a7r", "")
                .contains("\u00a7");
    }

    /** True when the raw text carries the bold code anywhere (elite mob names). */
    public static boolean hasBold(String raw) {
        return raw.contains("\u00a7l");
    }

    /** The level of a "[Lv 12]" / "[Lv. 12]" tag in a name without colour codes, if it has one. */
    public static OptionalInt levelTag(String clean) {
        Matcher m = LEVEL_TAG.matcher(clean);
        return m.find() ? OptionalInt.of(Integer.parseInt(m.group(1))) : OptionalInt.empty();
    }

    /** A name without its level tag. */
    public static String withoutLevelTag(String clean) {
        return LEVEL_TAG.matcher(clean).replaceAll("");
    }

    /** A number as the server writes it, with thousands separators. */
    public static long num(String s) {
        return Long.parseLong(s.replace(",", ""));
    }

    /** True when the formatting codes immediately before {@code name} in the raw text include bold (the l code). */
    public static boolean isBold(String raw, String name) {
        int i = raw.indexOf(name);
        if (i < 0) return false;
        int j = i;
        while (j >= 2 && raw.charAt(j - 2) == '§') j -= 2;
        return raw.substring(j, i).toLowerCase(Locale.ROOT).contains("§l");
    }

    /** Drops leading element glyphs like "☣ " from mob names. */
    public static String stripGlyphs(String s) {
        return s.replaceFirst("^[^\\p{L}\\p{N}]+\\s*", "").trim();
    }

    /** First legacy colour code of a string ('6' gold, 'e' yellow ...), or 0. */
    public static char firstColour(String raw) {
        if (raw == null) return 0;
        for (int i = 0; i + 1 < raw.length(); i++) {
            if (raw.charAt(i) == '§' && "0123456789abcdef".indexOf(raw.charAt(i + 1)) >= 0) return raw.charAt(i + 1);
        }
        return 0;
    }
}
