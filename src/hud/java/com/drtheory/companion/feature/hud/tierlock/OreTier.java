package com.drtheory.companion.feature.hud.tierlock;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The tier of an ore item: its lore line "⛏ T5 Gemstone", else its {@code dr:ore_type}. Pure. */
final class OreTier {

    private static final Pattern LORE_TIER = Pattern.compile("\\bT([1-5])\\b");

    /** The tier from the lore lines (colour codes allowed) or, when none has one, from the ore type; 0 when unknown. */
    static int of(String oreType, List<String> lore) {
        if (lore != null) {
            for (String line : lore) {
                Matcher m = LORE_TIER.matcher(line);
                if (line.contains("⛏") && m.find()) return Integer.parseInt(m.group(1));
            }
        }
        return byType(oreType);
    }

    private static int byType(String oreType) {
        if (oreType == null) return 0;
        String t = oreType.toUpperCase(Locale.ROOT);
        if (t.startsWith("COPPER") || t.startsWith("COAL")) return 1;
        if (t.startsWith("TIN") || t.startsWith("EMERALD")) return 2;
        if (t.startsWith("IRON") || t.startsWith("AMETHYST")) return 3;
        if (t.startsWith("MITHRIL") || t.startsWith("LAPIS")) return 4;
        if (t.startsWith("ORICHALCUM") || t.startsWith("HELLSTAR")) return 5;
        return 0;
    }

    private OreTier() {}
}
