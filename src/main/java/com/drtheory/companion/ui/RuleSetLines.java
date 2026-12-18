package com.drtheory.companion.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * A run's rule sets as the run views show them (Augments and Orbing tabs): the saved text "Set 1: !DEX Rare + STR Epic | Set 2: …" becomes
 * one heading per set and one line per target, a red square for a required ("!") target and a grey one for the others, so a long set no
 * longer runs off the pane. Pure.
 */
public final class RuleSetLines {

    public static List<String> of(String sets) {
        List<String> out = new ArrayList<>();
        if (sets == null || sets.isBlank()) return out;
        for (String set : sets.split(" \\| ")) {
            int colon = set.indexOf(':');
            String name = colon < 0 ? set.trim() : set.substring(0, colon).trim();
            out.add("§f§l" + name);
            if (colon < 0) continue;
            for (String t : set.substring(colon + 1).split(" \\+ ")) {
                String s = t.trim();
                if (s.isEmpty()) continue;
                boolean must = s.startsWith("!");
                out.add("   " + (must ? "§c■ §f" + s.substring(1).trim() : "§7■ §f" + s));
            }
        }
        return out;
    }

    private RuleSetLines() {}
}
