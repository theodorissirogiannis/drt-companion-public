package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.feature.wiki.WikiDungeons;
import java.util.ArrayList;
import java.util.List;

/** The wiki's Dungeoneer modifiers as the core's {@link DungeonModifier}: the one tie between the key builder and the wiki module. */
public final class WikiModifiers {

    private WikiModifiers() {}

    /** A modifier of the wiki, as the key builder knows it. */
    public static DungeonModifier of(WikiDungeons.Modifier m) {
        return new DungeonModifier(
                DungeonModifier.typeOf(m.name()),
                m.name(),
                m.loot(),
                m.damage(),
                m.stack(),
                m.rarity(),
                m.difficulty(),
                m.effect());
    }

    /** Every modifier of the wiki that a dungeon of {@code tier} offers (the common ones, and the tier 5 ones in tier 5). */
    public static List<DungeonModifier> forTier(int tier) {
        WikiDungeons.Modifiers m = WikiDungeons.modifiers();
        List<DungeonModifier> out = new ArrayList<>();
        for (WikiDungeons.Modifier w : m.common()) out.add(of(w));
        if (tier == 5) for (WikiDungeons.Modifier w : m.t5()) out.add(of(w));
        return out;
    }
}
