package com.drtheory.companion.core.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What DR told on entering the current dungeon, for the Dungeon bar: the key's modifiers ("Dungeon Modifiers:" then "- …" lines; DR sums
 * the modifiers' damage bonuses into one line), the loot multipliers, the mob health scaling and the Orb of Transcendence chance. Without
 * modifiers DR sends only the health scaling. Immutable; {@link #lines()} is pure.
 */
public record DungeonInfo(
        String name,
        List<String> modifiers,
        Double baseMult,
        Double completionMult,
        Double mobScaling,
        Integer players,
        Double transcendenceChance) {

    public DungeonInfo {
        modifiers = modifiers == null ? List.of() : List.copyOf(modifiers);
    }

    /** One line per fact, modifiers first: the small print under the Dungeon bar. Each line is a {kind, text} pair; kind "mod" or "info". */
    public List<String[]> lines() {
        List<String[]> out = new ArrayList<>();
        for (String m : modifiers) out.add(new String[] {"mod", m});
        if (baseMult != null || completionMult != null) {
            String l = "Loot " + (baseMult != null ? "x" + num(baseMult) : "");
            if (completionMult != null)
                l += (baseMult != null ? ", " : "") + "x" + num(completionMult) + " on completion";
            out.add(new String[] {"info", l});
        }
        if (mobScaling != null) {
            out.add(new String[] {
                "info",
                "Mob health x" + String.format(Locale.ROOT, "%.2f", mobScaling)
                        + (players != null ? " (" + players + (players == 1 ? " player)" : " players)") : "")
            });
        }
        if (transcendenceChance != null)
            out.add(new String[] {"info", num(transcendenceChance) + "% Orb of Transcendence from the final boss"});
        return out;
    }

    private static String num(double d) {
        String s = String.format(Locale.ROOT, "%.2f", d);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }
}
