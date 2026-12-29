package com.drtheory.companion.core.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The name of one row of the Statistics tables: the table ({@code T1}..{@code T15}) and the key fields of
 * {@code base_rates.json}, written as {@code T1|elite=false,tier=3} with the fields sorted by name, so a row of the bundled data and a row
 * counted live have the same text.
 */
public final class StatsKey {

    private StatsKey() {}

    /** The row name for {@code table} and the fields given as name, value, name, value... (a value is a string, number or boolean). */
    public static String of(String table, Object... fields) {
        Map<String, String> sorted = new TreeMap<>();
        for (int i = 0; i + 1 < fields.length; i += 2) sorted.put(fields[i].toString(), fields[i + 1].toString());
        return of(table, sorted);
    }

    /** The row name for {@code table} and the fields. */
    public static String of(String table, Map<String, String> fields) {
        List<String> parts = new ArrayList<>();
        new TreeMap<>(fields).forEach((k, v) -> parts.add(k + "=" + v));
        return table + "|" + String.join(",", parts);
    }

    /** The table of a row name ({@code T1} of {@code T1|tier=3}). */
    public static String table(String key) {
        int bar = key.indexOf('|');
        return bar < 0 ? key : key.substring(0, bar);
    }

    /** The fields of a row name; an empty map for a text that is not one. */
    public static Map<String, String> fields(String key) {
        Map<String, String> out = new TreeMap<>();
        int bar = key.indexOf('|');
        if (bar < 0 || bar == key.length() - 1) return out;
        // a value may hold a comma ("Arethusa, The Empress"): a field starts at "name=" after a comma, so split on the
        // commas that
        // are followed by a field name and "="
        String body = key.substring(bar + 1);
        int start = 0;
        for (int i = 0; i <= body.length(); i++) {
            if (i < body.length() && !(body.charAt(i) == ',' && startsField(body, i + 1))) continue;
            String part = body.substring(start, i);
            int eq = part.indexOf('=');
            if (eq > 0) out.put(part.substring(0, eq), part.substring(eq + 1));
            start = i + 1;
        }
        return out;
    }

    private static boolean startsField(String s, int from) {
        int i = from;
        while (i < s.length() && Character.isLetter(s.charAt(i))) i++;
        return i > from && i < s.length() && s.charAt(i) == '=';
    }
}
