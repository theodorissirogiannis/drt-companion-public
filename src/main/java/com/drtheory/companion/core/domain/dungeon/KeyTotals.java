package com.drtheory.companion.core.domain.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The numbers and the text of a key: its totals and the party message built from it. Pure. */
public final class KeyTotals {

    /** What a key adds up to. */
    public record Totals(double lootMultiplier, int damagePct, int fragments) {}

    /** DR's chat and command line limit. */
    public static final int LIMIT = 256;

    private KeyTotals() {}

    /**
     * The totals of {@code quantities} (type to quantity): loot multiplier = 1 + the sum of loot x quantity, monster damage = the sum of
     * damage x quantity (a percent), fragments = the sum of quantities (one Dungeon Key Fragment each). A type {@code mods} does not know
     * costs a fragment and adds nothing else.
     */
    public static Totals totals(Map<String, Integer> quantities, Map<String, DungeonModifier> mods) {
        double loot = 1;
        int damage = 0, fragments = 0;
        for (Map.Entry<String, Integer> e : quantities.entrySet()) {
            int q = Math.max(0, e.getValue());
            fragments += q;
            DungeonModifier m = mods.get(e.getKey());
            if (m == null) continue;
            loot += m.loot() * q;
            damage += m.damage() * q;
        }
        return new Totals(Math.round(loot * 1000) / 1000.0, damage, fragments);
    }

    /** {@code "+0.15x"}-style text of a loot multiplier. */
    public static String lootText(double multiplier) {
        return String.format(Locale.ROOT, "%.2fx", multiplier);
    }

    /** The prefix as it is typed: trimmed, then one space (nothing for an empty prefix). */
    public static String prefix(String setting) {
        String p = setting == null ? "" : setting.strip();
        return p.isEmpty() ? "" : p + " ";
    }

    /** {@code "5x Minion Armor Increase"}. */
    public static String entry(int quantity, String name) {
        return quantity + "x " + name;
    }

    /**
     * The message(s) that tell a party about a key: {@code <prefix>T5 key "<name>": 2x Monster Rarity, 5x Minion Armor Increase}. A
     * message over {@code limit} characters is split at ", " into parts that each name the key and count ("T5 key "Farm" 1/2: ...").
     */
    public static List<String> messages(String prefix, int tier, String keyName, List<String> entries, int limit) {
        String head = "T" + tier + " key \"" + keyName + "\"";
        String whole = prefix + head + ": " + String.join(", ", entries);
        if (whole.length() <= limit || entries.size() <= 1) return List.of(whole);
        // The count is unknown until the parts are cut: cut with the widest header ("9/9"), then number them.
        String widest = prefix + head + " 9/9: ";
        List<List<String>> parts = new ArrayList<>();
        List<String> cur = new ArrayList<>();
        int len = widest.length();
        for (String e : entries) {
            int add = e.length() + (cur.isEmpty() ? 0 : 2);
            if (!cur.isEmpty() && len + add > limit) {
                parts.add(cur);
                cur = new ArrayList<>();
                len = widest.length();
                add = e.length();
            }
            cur.add(e);
            len += add;
        }
        if (!cur.isEmpty()) parts.add(cur);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++)
            out.add(prefix + head + " " + (i + 1) + "/" + parts.size() + ": " + String.join(", ", parts.get(i)));
        return out;
    }
}
