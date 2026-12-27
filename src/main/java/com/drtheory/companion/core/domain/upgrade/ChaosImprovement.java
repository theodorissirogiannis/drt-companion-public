package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.domain.item.StatLine;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What an Orb of Chaos did to a surviving item: one of the results DR gives. Each shows on the item like this (observed
 * 2026-12-26 on 63 chaosed mythic items; every result also sets the "Chaotic" line and flag 16):
 *
 * <ul>
 *   <li>{@link #TRANSCEND}: the mythic becomes a red mythic, as an Orb of Transcendence does: {@code dr:mythic} rises (1 to
 *       2) and the rolls move to the new rarity's ranges; the item level stays.
 *   <li>{@link #PLUS_FIVE_LEVELS}: {@code dr:level} (and the "[Lv N]" lore line) rises by 5 and every range moves up with
 *       it (only below level 100). Read from the level alone: the rolls often show at their range top afterwards (48 of 48
 *       samples on 2026-12-26), so a maxed item with a higher level is this result, not 100% everything.
 *   <li>{@link #PLUS_THREE_ENCHANTS}: the enchant level ({@code dr:enchant_level}) rises (0 to 3 on every sample). Any rise
 *       counts, so an item that stops at the enchant cap (+7 or +8 to +9) is read the same; no other result changes it.
 *   <li>{@link #ONE_MORE_LINE}: one more stat line (normal items only).
 *   <li>{@link #ALL_MAX}: the item level stays and every rolled line shows its range's top value.
 *   <li>{@link #AUGMENT_ALL}: red mythic items only: every stat line gains an augment bonus (about +25%, shown after the
 *       value, e.g. {@code STR: +368 +92 (352-375)}), on any number of lines.
 * </ul>
 *
 * {@link #OTHER} is the fallback when none of those fits; its changed lines go to the row's detail. Pure.
 */
public enum ChaosImprovement {
    PLUS_THREE_ENCHANTS,
    ONE_MORE_LINE,
    ALL_MAX,
    PLUS_FIVE_LEVELS,
    TRANSCEND,
    AUGMENT_ALL,
    OTHER;

    /** The label on the Odds and Statistics pages. */
    public String label() {
        return switch (this) {
            case PLUS_THREE_ENCHANTS -> "+3 enchants";
            case ONE_MORE_LINE -> "one more line";
            case ALL_MAX -> "100% everything";
            case PLUS_FIVE_LEVELS -> "+5 levels";
            case TRANSCEND -> "Transcend (red mythic)";
            case AUGMENT_ALL -> "Augment every line";
            case OTHER -> "other change";
        };
    }

    /** The label for a result on an item of group {@code g}: on a mythic or red mythic item the +5 levels result is also 100% everything. */
    public String label(UpgradeStats.Group g) {
        return g != UpgradeStats.Group.NORMAL && this == PLUS_FIVE_LEVELS ? "+5 levels & 100% everything" : label();
    }

    /** The stat lines of a clean lore: "NAME: value (range)". */
    public static List<String> statLines(List<String> lore) {
        List<String> out = new ArrayList<>();
        for (String l : lore) {
            String s = l.strip();
            if (!StatLine.statOf(s).isEmpty()
                    && !StatLine.splitRange(s.substring(s.indexOf(':') + 1))
                            .range()
                            .isEmpty()) out.add(s);
        }
        return out;
    }

    /** The result from the item before to the item after. */
    public static ChaosImprovement of(UpgradeItem before, UpgradeItem after) {
        List<String> b = statLines(before.lore()), a = statLines(after.lore());
        if (after.mythic() > before.mythic() && before.mythic() > 0) return TRANSCEND;
        if (after.level() > before.level()) return PLUS_THREE_ENCHANTS;
        if (a.size() > b.size()) return ONE_MORE_LINE;
        // Read before the rolls: after +5 levels the rolls can read as maxed against the old ranges.
        if (after.itemLevel() > before.itemLevel() && before.itemLevel() > 0) return PLUS_FIVE_LEVELS;
        if (augmentsEveryLine(b, a)) return AUGMENT_ALL;
        if (!a.isEmpty() && a.size() == b.size() && allMax(a) && !allMax(b)) return ALL_MAX;
        return OTHER;
    }

    private static final String NUM = "\\d[\\d,]*(?:\\.\\d+)?%?";
    private static final Pattern BONUS =
            Pattern.compile("^[+-]?" + NUM + "(?:\\s*-\\s*" + NUM + ")?\\s+\\+" + NUM + "(?:\\s*-\\s*" + NUM + ")?$");

    /** Whether a stat line's value carries an augment bonus after the value ("+368 +92 (352-375)"). */
    static boolean hasBonus(String line) {
        return BONUS.matcher(StatLine.splitRange(line.substring(line.indexOf(':') + 1))
                        .value())
                .matches();
    }

    /** Whether {@code after} has the stat lines of {@code before} and every one carries an augment bonus that some line of {@code before} lacked. */
    static boolean augmentsEveryLine(List<String> before, List<String> after) {
        if (after.isEmpty() || after.size() != before.size()) return false;
        for (int i = 0; i < after.size(); i++)
            if (!StatLine.statOf(after.get(i)).equals(StatLine.statOf(before.get(i)))) return false;
        boolean lacked = false;
        for (String l : before) if (!hasBonus(l)) lacked = true;
        for (String l : after) if (!hasBonus(l)) return false;
        return lacked;
    }

    /**
     * Whether the {@code detail} of a row recorded as "other" shows an augment bonus on every line it lists (rows of earlier jars
     * had no result for it); false for a detail without a stat line or with a changed line count.
     */
    public static boolean detailAugmentsEveryLine(String detail) {
        if (detail == null || detail.isEmpty()) return false;
        int lines = 0;
        for (String seg : detail.split("; ")) {
            String s = seg.strip();
            if (s.endsWith(" lines")) return false;
            if (StatLine.statOf(s).isEmpty()
                    || StatLine.splitRange(s.substring(s.indexOf(':') + 1))
                            .range()
                            .isEmpty()) continue;
            if (!hasBonus(s)) return false;
            lines++;
        }
        return lines > 0;
    }

    /** A short description of the change: the stat lines that differ, "" when none do. */
    public static String detail(UpgradeItem before, UpgradeItem after) {
        List<String> b = statLines(before.lore()), a = statLines(after.lore());
        StringBuilder s = new StringBuilder();
        int d = a.size() - b.size();
        if (d != 0) s.append(d > 0 ? "+" : "").append(d).append(" lines");
        List<String> changed = new ArrayList<>();
        for (String l : a) if (!b.contains(l)) changed.add(l);
        if (!changed.isEmpty()) {
            if (s.length() > 0) s.append("; ");
            s.append(String.join("; ", changed.subList(0, Math.min(3, changed.size()))));
        }
        if (after.level() != before.level())
            s.append(s.length() > 0 ? "; " : "").append("+").append(after.level());
        return s.toString();
    }

    /** Whether every line with a spread shows its top value (a line whose range is a single number counts as maxed). */
    static boolean allMax(List<String> lines) {
        boolean any = false;
        for (String l : lines) {
            StatLine.Split sp = StatLine.splitRange(l.substring(l.indexOf(':') + 1));
            String[] parts = StatLine.parts(sp.range());
            double[] values = RangeSpread.parseValues(sp.value(), parts.length);
            for (int i = 0; i < parts.length; i++) {
                RangeSpread r = RangeSpread.parse(parts[i]);
                if (r == null || Double.isNaN(values[i])) return false;
                if (r.hi() > r.lo()) any = true;
                if (values[i] < r.hi() - 1e-9) return false;
            }
        }
        return any;
    }

    /** The enum for a name in a row, or {@link #OTHER} for a name of an older jar's kinds (more_stats, same_stats, ...); null for none. */
    public static ChaosImprovement byName(String name) {
        if (name == null || name.isEmpty()) return null;
        if (name.equalsIgnoreCase("plus_nine")) return PLUS_THREE_ENCHANTS;
        if (name.equalsIgnoreCase("transmute")) return TRANSCEND; // the name of an earlier jar's rows
        for (ChaosImprovement c : values()) if (c.name().equalsIgnoreCase(name)) return c;
        return OTHER;
    }
}
