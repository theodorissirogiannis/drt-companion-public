package com.drtheory.companion.feature.run.parse;

import com.drtheory.companion.core.text.Strip;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translator for the item shown in a "X dropped: SHOW" hover. The hover carries only display data (name and lore, no
 * {@code dr:*} keys), so the rarity and level come from the last lore lines: "Rare [Lv 18]" since 2026-11, or "Rare"
 * plus a "Level: N" line on older items. "Mythic" in {@code §6} is MYTHIC, in {@code §4} RED_MYTHIC (verified).
 */
public final class HoverRules {

    private static final Pattern LEVEL = Pattern.compile("^Level: (\\d+)");
    private static final Pattern RARITY =
            Pattern.compile("(?:Transmuted )?(Common|Uncommon|Rare|Epic|Legendary|Mythic)(?: \\[Lv (\\d+)\\])?$");

    private HoverRules() {}

    /**
     * What the lore says.
     *
     * @param level the item level, 0 when the lore has none
     * @param rarity the rarity as an upper-case name, null when the lore has none
     */
    public record Lore(int level, String rarity) {}

    /** Reads the level and rarity out of the colour-coded lore lines. */
    public static Lore lore(List<String> lines) {
        int level = 0;
        String rarity = null;
        for (String raw : lines) {
            String l = Strip.strip(raw).trim();
            Matcher m = LEVEL.matcher(l);
            if (m.find()) level = Integer.parseInt(m.group(1));
            m = RARITY.matcher(l);
            if (m.find()) {
                rarity = m.group(1).toUpperCase(Locale.ROOT);
                if (m.group(2) != null) level = Integer.parseInt(m.group(2));
                if (rarity.equals("MYTHIC") && raw.contains("\u00a74")) rarity = "RED_MYTHIC";
            }
        }
        return new Lore(level, rarity);
    }

    /** DR weapon classes by vanilla item: shovel = mace / club, hoe = scythe / sickle (as seen in capture NBT). */
    public static String slot(String id) {
        if (id.endsWith("_helmet")) return "HELMET";
        if (id.endsWith("_chestplate")) return "CHESTPLATE";
        if (id.endsWith("_leggings")) return "LEGGINGS";
        if (id.endsWith("_boots")) return "BOOTS";
        if (id.endsWith("_sword")) return "SWORD";
        if (id.endsWith("_axe")) return "AXE";
        if (id.endsWith("_shovel")) return "MACE";
        if (id.endsWith("_hoe")) return "SCYTHE";
        if (id.equals("bow")) return "CROSSBOW"; // DR has no bows any more: an old stack with a bow id is a crossbow
        if (id.equals("crossbow")) return "CROSSBOW";
        if (id.equals("shield")) return "SHIELD";
        return null;
    }
}
