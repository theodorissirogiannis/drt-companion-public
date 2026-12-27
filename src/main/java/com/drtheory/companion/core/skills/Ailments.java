package com.drtheory.companion.core.skills;

import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The ailments DR puts on the player, each as a hidden vanilla effect (the owner's recorded test of 2026-12-26), with what
 * each does. Void has no known effect id and is not listed.
 */
public final class Ailments {

    private Ailments() {}

    /**
     * One ailment: its settings key, the vanilla effect id it rides on, DR's name for the afflicted state, what it does and
     * the effect's full length in ticks (the bar's scale).
     */
    public record Ailment(String key, String effect, String name, String text, int ticks) {}

    /** Scorch, Shock, Chill, Purify, Poison, Glow and the cleave's Slow, in the order the rows list them. */
    public static final List<Ailment> ALL = List.of(
            new Ailment("scorch", "bad_omen", "Scorched", "taking 15% more damage", 159),
            new Ailment("shock", "trial_omen", "Shocked", "taking more damage", 159),
            new Ailment("chill", "wind_charged", "Chilled", "less energy", 159),
            new Ailment("purify", "weakness", "Purified", "dealing 20% less damage", 159),
            new Ailment("poison", "poison", "Poisoned", "no HP regeneration", 159),
            new Ailment("glow", "glowing", "Glowing", "visible through walls", 159),
            new Ailment("slow", "slowness", "Slowed", "moving slower", 59));

    /** The ailment on vanilla effect {@code id} ("minecraft:bad_omen" or "bad_omen"), or null for any other effect. */
    public static @Nullable Ailment byEffect(@Nullable String id) {
        if (id == null) return null;
        String path = id.toLowerCase(Locale.ROOT);
        int colon = path.indexOf(':');
        if (colon >= 0) path = path.substring(colon + 1);
        for (Ailment a : ALL) if (a.effect().equals(path)) return a;
        return null;
    }

    /** The ailment of that display name ("Scorched"), or null. */
    public static @Nullable Ailment byName(@Nullable String name) {
        for (Ailment a : ALL) if (a.name().equals(name)) return a;
        return null;
    }
}
