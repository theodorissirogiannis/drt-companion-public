package com.drtheory.companion.core.domain.worldevent;

import com.drtheory.companion.core.text.Glyphs;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text helpers of the timed events (hot zone, conquest): the server wraps its lines in colour codes and private-use glyphs, and the
 * tab-list header runs its lines together ("Conquest: Frostspire Peak 19mHot Zone: Avalon 4m"). Pure.
 */
public final class EventText {

    private static final Pattern DURATION = Pattern.compile("^(?:\\d+\\s*[hms]\\s*)+$");

    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([hms])");

    /** The text without section-sign colour codes and private-use glyphs. */
    public static String plain(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7') {
                i++;
                continue;
            }
            if (Glyphs.isPrivateUse(c)) continue;
            b.append(c);
        }
        return b.toString();
    }

    /** "1h 5m" / "23m" / "40s" / "9m 10s" in seconds (0 when nothing parses). */
    public static long seconds(String parts) {
        long secs = 0;
        Matcher p = PART.matcher(parts);
        while (p.find()) {
            long n = Long.parseLong(p.group(1));
            secs += switch (p.group(2)) {
                case "h" -> n * 3600;
                case "m" -> n * 60;
                default -> n;
            };
        }
        return secs;
    }

    /** The time token that ends a place: "1h 5m", "9m 10s", "23m", "40s"; what follows it (a run-together line) is not part of it. */
    private static final String TIME = "(?:\\d+\\s*h\\s*)?(?:\\d+\\s*m\\s*)?(?:\\d+\\s*s)?";

    /**
     * A tab-header line "{label}: {place} {time}" anywhere in the text: {place, seconds as text} or null. The place ends at the first
     * time token ({@code (\d+)h}, {@code (\d+)m}, {@code (\d+)s}, in that order), whatever runs on after it ("58mdog0/0 online",
     * "19mHot Zone": the tab header's lines run together once the glyphs and colour codes are gone), so neither a lower-case start of
     * the next line nor a number further on is read as part of the place or the time.
     */
    public static String[] labelled(String text, String label) {
        if (text == null) return null;
        String t = plain(text);
        int at = t.indexOf(label + ":");
        if (at < 0) return null;
        Matcher m = Pattern.compile(Pattern.quote(label) + ":\\s*([^\\n]+?)\\s+(?=\\d+\\s*[hms])(" + TIME + ")")
                .matcher(t.substring(at));
        if (!m.find()) return null;
        return new String[] {m.group(1).trim(), String.valueOf(seconds(m.group(2)))};
    }

    /** "9m 10s" / "23m" / "40s" / "1h 5m" as the objectives panel and the tab header write it, in seconds; -1 when the text is no such time. */
    public static long clock(String text) {
        if (text == null) return -1;
        String t = plain(text).trim();
        if (!DURATION.matcher(t).matches()) return -1;
        return seconds(t);
    }

    /**
     * An objectives-panel entry "{label}, {time}, {place}" among the panel's texts in order (the Hot Zone one: "Hot Zone", "23m 10s",
     * "Frozen North"): {place, seconds} or null when there is no such entry with a readable time.
     */
    public static Object[] entry(List<String> texts, String label) {
        for (int i = 0; i < texts.size(); i++) {
            if (!plain(texts.get(i)).trim().equalsIgnoreCase(label)) continue;
            long secs = i + 1 < texts.size() ? clock(texts.get(i + 1)) : -1;
            if (secs < 0) continue;
            String place = i + 2 < texts.size() ? plain(texts.get(i + 2)).trim() : "";
            return new Object[] {place, secs};
        }
        return null;
    }

    /** "23m 10s" style for a remaining time. */
    public static String format(long seconds) {
        long s = Math.max(0, seconds);
        if (s >= 3600) return (s / 3600) + "h " + (s / 60 % 60) + "m";
        if (s >= 60) return (s / 60) + "m " + (s % 60 < 10 ? "0" : "") + (s % 60) + "s";
        return s + "s";
    }

    private EventText() {}
}
