package com.drtheory.companion.feature.map.obs;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the fishing line {@code You caught 4 Raw Sardine!} (also {@code ... Raw Sardine of Luck!}). The species is the
 * item without "Raw " and without the " of ..." suffix; the full item name is kept too. Pure.
 */
public final class CatchParser {

    private static final Pattern LINE = Pattern.compile("^\\s*You caught (?:(\\d+|an?) )?(.+?)\\s*!\\s*$");

    /** count = how many fish items the message names; item = "Raw Sardine of Luck"; species = "Sardine". */
    public record Catch(int count, String item, String species) {}

    /** The catch a clean chat line announces, or null. */
    public static Catch parse(String clean) {
        if (clean == null) return null;
        Matcher m = LINE.matcher(clean);
        if (!m.matches()) return null;
        String n = m.group(1);
        int count = 1;
        if (n != null && Character.isDigit(n.charAt(0))) {
            try {
                count = Integer.parseInt(n);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        String item = m.group(2).trim();
        if (item.isEmpty() || item.chars().allMatch(Character::isDigit)) return null;
        return new Catch(Math.max(count, 1), item, species(item));
    }

    /** "Raw Sardine of Luck" -> "Sardine". */
    public static String species(String item) {
        String s = display(item);
        int of = s.indexOf(" of ");
        return of > 0 ? s.substring(0, of) : s;
    }

    /** The item name without the leading "Raw ": "Raw Sardine of Luck" -> "Sardine of Luck". */
    public static String display(String item) {
        return item.startsWith("Raw ") ? item.substring(4) : item;
    }

    private CatchParser() {}
}
