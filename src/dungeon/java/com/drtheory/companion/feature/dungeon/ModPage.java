package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A Dungeoneer modifier page read from its items: the item's own loot and stack limit, the wiki's difficulty and damage. Pure. */
public final class ModPage {

    private static final Pattern LOOT = Pattern.compile("Loot Multiplier:\\s*\\+?([\\d.]+)x");
    private static final Pattern STACK = Pattern.compile("Stack Limit:\\s*(\\d+)");
    private static final String PREFIX = "Dungeon Modifier:";

    private ModPage() {}

    /**
     * The modifier an item of the page stands for.
     *
     * @param itemName the item's name ("Dungeon Modifier: Monster Rarity")
     * @param modifierType {@code dr:modifier_type} ({@code MONSTER_RARITY}), may be empty
     * @param rarity {@code dr:rarity} ("EPIC"), may be empty
     * @param lore the item's lore lines, without colour codes
     * @param wiki the wiki's modifiers of the page's dungeon
     */
    public static DungeonModifier fromItem(
            String itemName, String modifierType, String rarity, List<String> lore, List<DungeonModifier> wiki) {
        String name = itemName.replaceFirst("(?i)^\\s*" + PREFIX + "\\s*", "").trim();
        DungeonModifier w = DungeonModifier.match(wiki, name, modifierType);
        double loot = w == null ? 0 : w.loot();
        int stack = w == null ? 1 : w.stack();
        for (String l : lore) {
            Matcher m = LOOT.matcher(l);
            if (m.find()) loot = Double.parseDouble(m.group(1));
            m = STACK.matcher(l);
            if (m.find()) stack = Integer.parseInt(m.group(1));
        }
        // The wiki's type is the one keys and past runs use, so a typo in either name still lands on one type.
        String type = w != null ? w.type() : !modifierType.isEmpty() ? modifierType : DungeonModifier.typeOf(name);
        String rar = !rarity.isEmpty() ? capitalise(rarity) : w == null ? "" : w.rarity();
        return new DungeonModifier(
                type,
                name,
                loot,
                w == null ? 0 : w.damage(),
                Math.max(1, stack),
                rar,
                w == null ? "" : w.difficulty(),
                w == null ? "" : w.effect());
    }

    private static String capitalise(String s) {
        return s.isEmpty()
                ? s
                : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }
}
