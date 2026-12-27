package com.drtheory.companion.core.skills;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Which status effects the HUD leaves out because something else already shows what gave them (owner's recorded data, 2026-12: 2,650
 * The Fast casts and 30 Speed beacons with their effects; docs/hud-elements.md has the table). An effect hides when
 * <ul>
 *   <li>a class ability that gives it is running (the ability has its own bar), or
 *   <li>a beacon buff of the same name runs (the beacon has its own row).
 * </ul>
 * An effect whose source has no row of its own (a Health Potion's Regeneration, a food's Saturation) still shows, and so do Hero of the
 * Village, Blindness and Nausea (owner, 2026-12-26). Pure logic.
 */
public final class EffectSources {

    private EffectSources() {}

    /** What is running now: the class abilities and the beacon buffs. */
    public interface Active {
        /** Whether class ability {@code name} runs (or ran a moment ago, as the effect outlasts its chat line by a hair). */
        boolean ability(String name);

        /** Whether a beacon buff whose text starts with {@code title} (case ignored) runs. */
        boolean beacon(String title);
    }

    /** One effect's sources: the class abilities that give it and whether a beacon can. */
    public record Rule(String effect, List<String> abilities, boolean beacon) {}

    private static final List<Rule> RULES = List.of(
            new Rule("speed", List.of("The Fast"), true),
            new Rule("strength", List.of("The Fast", "Berserk"), false),
            new Rule("resistance", List.of("Divine Protection", "Berserk"), false),
            new Rule("saturation", List.of(), true));

    /** The rules, for the docs and the tests. */
    public static List<Rule> rules() {
        return RULES;
    }

    /** Whether the HUD hides vanilla effect {@code id} ("minecraft:speed" or "speed") now. */
    public static boolean hidden(@Nullable String id, Active active) {
        String path = path(id);
        for (Rule r : RULES) {
            if (!r.effect().equals(path)) continue;
            for (String a : r.abilities()) if (active.ability(a)) return true;
            return r.beacon() && active.beacon(path.replace('_', ' '));
        }
        return false;
    }

    /** Whether vanilla effect {@code id} is already shown as an ailment whose display name is in {@code shown} (the ailment's row carries the mod's timing, so DR's icon is dropped). */
    public static boolean shownAsAilment(@Nullable String id, Collection<String> shown) {
        Ailments.Ailment a = Ailments.byEffect(id);
        return a != null && shown.contains(a.name());
    }

    private static String path(@Nullable String id) {
        if (id == null) return "";
        String p = id.toLowerCase(Locale.ROOT);
        int colon = p.indexOf(':');
        return colon >= 0 ? p.substring(colon + 1) : p;
    }
}
