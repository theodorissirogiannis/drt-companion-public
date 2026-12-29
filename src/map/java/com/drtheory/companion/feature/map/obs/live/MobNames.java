package com.drtheory.companion.feature.map.obs.live;

import com.drtheory.companion.core.config.NamedElites;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.Map;

/**
 * Name and tier rules for DR mobs, pure (no Minecraft types).
 * <ul>
 * <li>A mob is called "&lt;adjective&gt; &lt;noun&gt;" ("Gloomy Bandit", "Greedy Loot Slime", "Smelly Rat"): the
 *     adjective is one word and only flavour (it is random per mob), the noun is one or more words. The <b>base
 *     name</b> is the name without its first word when it has two or more words, so "Greedy Loot Slime" and "Pretty
 *     Loot Slime" are both "Loot Slime". Single-word names stay as they are. A name with a comma ("Mitsuki, The
 *     Dominator") is a named elite and is kept whole. No noun list is hard-coded: the full names seen per area are
 *     kept ({@link SpawnArea#names}) so a wrong cut shows in the data and the rule can be refined from it.</li>
 * <li>The <b>tier</b> is the name colour (T1 white, T2 green, T3 aqua, T4 light purple, T5 yellow, same as
 *     {@code DrColors}); when the colour isn't a tier colour the level decides (1-20 T1 ... 81+ T5, as KillTracker).</li>
 * </ul>
 */
public final class MobNames {

    /** The base name of a full mob name (see the class rule); empty for a blank name. */
    public static String base(String full) {
        if (full == null) return "";
        String n = full.trim().replaceAll("\\s+", " ");
        if (n.isEmpty() || n.indexOf(',') >= 0) return n;
        int sp = n.indexOf(' ');
        return sp < 0 ? n : n.substring(sp + 1);
    }

    /** As {@link #base(String)}, but a named elite ({@link NamedElites}) keeps its whole name ("Harbinger of Chaos" must not become "of Chaos"). */
    public static String base(String full, Map<String, Integer> named) {
        return NamedElites.match(named, full) != null && full != null
                ? full.trim().replaceAll("\\s+", " ")
                : base(full);
    }

    /** Tier from the name colour, else from the level, else 0. */
    public static int tier(int nameRgb, int level) {
        Tier t = Tier.fromRgb(nameRgb);
        return (t != Tier.NONE ? t : Tier.fromLevel(level)).number();
    }

    private MobNames() {}
}
