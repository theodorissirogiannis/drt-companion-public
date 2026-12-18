package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The slot box rules for items that carry no {@code rarity} or {@code tier} tag: trinkets and tablets show their
 * rarity from a lore line (or from the tablet's name), beacons show a tier from "Level: N", fish and ores from
 * "T5 Fish" / "T1 Gemstone". Takes clean strings (no § codes); Minecraft-free.
 */
public final class SlotBox {

    private static final String TABLET_PREFIX = "Fated Tablet: ";
    private static final Set<String> COMMON_TABLETS =
            Set.of("unbound fate", "the veil", "the turning key", "spoils of war", "abandoned wealth");
    private static final String LEGENDARY_TABLET = "the unshaped";
    private static final Pattern LEVEL = Pattern.compile("^\\s*Level:\\s*(\\d+)\\s*$");
    private static final Pattern TIER_LINE = Pattern.compile("(?:^|\\s)T([1-5])\\s+\\p{L}+\\s*$");
    private static final int RARITY_LINES = 4;

    /** The rarity name ({@code "EPIC"}) for a trinket or tablet from its lore and name; null when there is none. */
    public static String rarity(String type, String cleanName, List<String> cleanLore) {
        if (type == null) return null;
        if (type.equals("TRINKET")) return fromLore(cleanLore);
        if (!type.equals("TABLET")) return null;
        String fromLore = fromLore(cleanLore);
        if (fromLore != null) return fromLore;
        if (cleanName == null) return null;
        String n = cleanName.strip();
        if (n.startsWith(TABLET_PREFIX)) n = n.substring(TABLET_PREFIX.length());
        n = n.strip().toLowerCase(Locale.ROOT);
        if (COMMON_TABLETS.contains(n)) return "COMMON";
        return n.equals(LEGENDARY_TABLET) ? "LEGENDARY" : null;
    }

    /** The tier of a beacon, fish or ore from its lore; {@link Tier#NONE} for anything else. */
    public static Tier tier(String type, List<String> cleanLore) {
        if (type == null || cleanLore == null) return Tier.NONE;
        switch (type) {
            case "VOID_BEACON", "INFERNAL_BEACON" -> {
                for (String line : cleanLore) {
                    Matcher m = LEVEL.matcher(line);
                    if (m.matches()) return Tier.fromLevel(parse(m.group(1)));
                }
            }
            case "FISH", "ORE" -> {
                for (String line : cleanLore) {
                    Matcher m = TIER_LINE.matcher(line.strip());
                    if (m.find()) return Tier.of(Integer.parseInt(m.group(1)));
                }
            }
            default -> {}
        }
        return Tier.NONE;
    }

    private static int parse(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** A line that is only a rarity word ("Rare", "Transmuted Epic") in the first lines; "Random Rarity" is not one. */
    private static String fromLore(List<String> lore) {
        if (lore == null) return null;
        for (int i = 0; i < lore.size() && i < RARITY_LINES; i++) {
            String s = lore.get(i).strip();
            if (s.regionMatches(true, 0, "Transmuted ", 0, 11))
                s = s.substring(11).strip();
            for (Rarity r : Rarity.values()) if (r.display().equalsIgnoreCase(s)) return r.name();
        }
        return null;
    }

    private SlotBox() {}
}
