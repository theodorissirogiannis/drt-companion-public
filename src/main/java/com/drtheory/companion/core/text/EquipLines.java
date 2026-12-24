package com.drtheory.companion.core.text;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * DR's gear-change lines. A change prints "old item -> new item" (either side may be "None", the arrow grey) and, in the same
 * moment, one stat-difference line per stat: "+ 187 DEX", " -3 - -3% DMG REDUCTION", "+ 40/s HP REGEN", " -545 - -582 DMG", "+ 5% vs. MONSTERS" (a "vs. " prefix, then capitals). The
 * stat lines also exist outside such a block ("+ 90 HP" is a heal), so only the lines right behind an arrow line count: the block
 * stays open while stat lines keep coming within {@link #GAP_MS} of the last one and ends at the first other line. One instance per
 * stream of lines; feed it every line once, in order.
 */
public final class EquipLines {

    /** Longest pause inside a block: DR prints all of it in one tick (about 50 ms), the lines in the logs are at most ~15 ms apart. */
    static final long GAP_MS = 200;

    /** The arrow between the two items is grey ({@code §7 -> §r}); damage lines ("611 DMG -> X") colour it like the damage. */
    private static final String ARROW = "§7 -> §r";

    private static final Pattern STAT = Pattern.compile(
            "^\\s*[+-]\\s?\\d[\\d.,]*(?:\\s*-\\s*-?\\d[\\d.,]*)?(?:/s|%)?\\s+(?:vs\\.\\s+)?\\p{Lu}[\\p{Lu} /'%.-]*$");

    private long last = Long.MIN_VALUE / 2;
    private boolean open;

    /** The stat-line pattern by name, for the pattern registry (guards and dump). */
    public static Map<String, Pattern> patterns() {
        return Map.of("stat", STAT);
    }

    /** Whether a line is an equip arrow line ({@code raw} has the section-sign codes). */
    public static boolean isArrowLine(String raw, String clean) {
        return raw.contains(ARROW) && clean.contains(" -> ") && !clean.contains("DMG") && !clean.contains("HP]");
    }

    /** Whether a line has the shape of a stat-difference line. */
    public static boolean isStatLine(String clean) {
        return STAT.matcher(clean).matches();
    }

    /** Whether this line, arriving at {@code nowMs}, belongs to an equip block and is to be hidden from the main chat. */
    public boolean hides(String raw, String clean, long nowMs) {
        if (isArrowLine(raw, clean)) {
            open = true;
            last = nowMs;
            return true;
        }
        if (open && nowMs - last <= GAP_MS && isStatLine(clean)) {
            last = nowMs;
            return true;
        }
        open = false;
        return false;
    }
}
