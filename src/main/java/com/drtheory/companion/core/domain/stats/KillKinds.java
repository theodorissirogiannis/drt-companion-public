package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.EventMobs;
import com.drtheory.companion.core.domain.stats.LootFacts.KillKind;

/** What kind of kill a death of {@code name} in {@code dim} is (pure). */
public final class KillKinds {

    private KillKinds() {}

    /** Dungeon and rift dimensions first, then the event mobs by name, then the loot slimes; everything else is normal. */
    public static KillKind of(String dim, String name) {
        if (DrWorlds.isDungeonDimension(dim)) return KillKind.DUNGEON;
        if (DrWorlds.isRiftDimension(dim)) return KillKind.RIFT;
        if (name != null) {
            if (name.equals("Mystic Realmbinder")) return KillKind.REALMBINDER;
            if (name.startsWith("Rift ")) return KillKind.RIFT;
            if (EventMobs.EVENT_MOBS.contains(name) || EventMobs.EVENT_PACK.contains(name)) return KillKind.GATEWAY;
            if (name.endsWith("Slime")) return KillKind.SLIME;
        }
        return KillKind.NORMAL;
    }
}
