package com.drtheory.companion.core.chat;

import com.drtheory.companion.core.domain.GearKind;
import com.drtheory.companion.core.text.ItemName;
import com.drtheory.companion.core.text.Strip;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translator for the item shown in a "X dropped: SHOW" hover. The hover carries only display data (name and lore, no
 * {@code dr:*} keys), so the rarity and level come from the last lore lines: "Rare [Lv 18]" since 2026-11, or "Rare"
 * plus a "Level: N" line on older items. "Mythic" in {@code §6} is MYTHIC, in {@code §4} RED_MYTHIC (verified).
 */
public final class HoverRules {

    private static final Pattern LEVEL = Pattern.compile("^Level: (\\d+)");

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
            ItemName name = ItemName.trailing(l);
            if (name != null && name.rarity() != null) {
                rarity = name.id();
                if (name.level() > 0) level = name.level();
                if (rarity.equals("MYTHIC") && raw.contains("\u00a74")) rarity = "RED_MYTHIC";
            }
        }
        return new Lore(level, rarity);
    }

    /** The gear kind name of a vanilla item id ({@code POLEARM} for a shovel or mace, {@code SCYTHE} for a hoe), null for other items. */
    public static String slot(String id) {
        GearKind k = GearKind.of(id);
        return k == null ? null : k.name();
    }
}
