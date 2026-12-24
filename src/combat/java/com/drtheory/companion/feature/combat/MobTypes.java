package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.Names;
import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The type a mob belongs to, from its name, for the combat menu's per-opponent groups. DR names a mob "&lt;adjective&gt; &lt;type&gt;
 * [&lt;suffix&gt;]" ("Smelly Troll Warrior", "Infernal Skeleton", "Giant Orc"), puts a mark in front of an elite's name ("☣ Pretty
 * Bandit", "❄ Frozen Skeleton") and gives a named mob a comma or a possessive ("Mitsuki, The Dominator", "Mayel's Crewmate"). The type
 * is the rightmost word of {@link #TYPES}; a name without one keeps its last word (two words) or loses its adjective (more), and a
 * named mob, a damage source in capitals ("FALL", "IN FIRE") and a one-word name stay whole. Pure.
 */
public final class MobTypes {

    /** The type nouns ({@code data/mob_types.json}): the types of the spawn table (spawn_levels.json) and the nouns recorded fights showed. */
    private static final Set<String> TYPES = load();

    /** {@code data/mob_types.json}: {@code {"types": ["acolyte", ...]}}. */
    private static Set<String> load() {
        Set<String> t = new HashSet<>();
        JsonObject doc = BundledJson.object("/assets/drtcompanion/data/mob_types.json");
        if (doc != null && doc.has("types")) for (JsonElement e : doc.getAsJsonArray("types")) t.add(e.getAsString());
        return Set.copyOf(t);
    }

    /** The group a mob's name belongs to; "" for a blank name. */
    public static String of(String name) {
        String n = clean(name);
        if (n.isEmpty()) return "";
        if (n.equals(n.toUpperCase(Locale.ROOT)) && !n.matches(".*\\d.*")) return n; // FALL, IN FIRE, LAVA: not a mob
        if (n.indexOf(',') >= 0) return n; // a named mob
        String[] w = n.split(" ");
        if (w.length == 1) return n;
        for (int i = w.length - 1; i >= 0; i--) {
            String word = w[i].toLowerCase(Locale.ROOT);
            if (word.endsWith("'s")) word = word.substring(0, word.length() - 2);
            else if (word.endsWith("'")) continue;
            if (TYPES.contains(word)) return Character.toUpperCase(word.charAt(0)) + word.substring(1);
        }
        for (String x : w) if (x.equals("of") || x.equals("The")) return n;
        if (w.length == 2) return w[1];
        return n.substring(n.indexOf(' ') + 1);
    }

    /** The name without the elite mark and extra spaces: "☣ Pretty Bandit" is "Pretty Bandit". */
    public static String clean(String name) {
        return Names.clean(name);
    }

    private MobTypes() {}
}
