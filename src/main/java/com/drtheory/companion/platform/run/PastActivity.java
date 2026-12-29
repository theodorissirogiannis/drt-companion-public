package com.drtheory.companion.platform.run;

import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import java.util.List;

/**
 * The recorded history of one character as the events a live play would have announced: the kills, named-elite kills, gear drops and
 * completed dungeons of every run and outside-run. Capture provides it (it owns those files); a module that starts its counters from the
 * history reads it here instead of the files.
 */
public interface PastActivity {

    /**
     * The events of {@code player} before {@code cutoff} (epoch ms), run by run and, in a run, kills, then named-elite kills, then
     * drops, then dungeons, each in its file's order. Not sorted by time. Blocking: call it off the client thread.
     */
    List<DryFacts> of(String player, long cutoff);

    /** Recorded dry events from the character's live or test shard partition. */
    default List<DryFacts> of(String player, long cutoff, boolean testShard) {
        return testShard ? List.of() : of(player, cutoff);
    }

    /**
     * The same history as the facts the Statistics module counts live ({@link LootFacts}): your kills, the items linked to the kill they
     * dropped from, procs, mined ore, caught fish, opened chests and their loot, slime rolls, Realmbinder spawns, titans, Altar results and
     * finished dungeons, run by run, each kind in its file's order. Not sorted by time. Blocking: call it off the client thread. Nothing by
     * default.
     */
    default List<LootFacts> loot(String player, long cutoff) {
        return List.of();
    }

    /** Recorded loot from the character's live or test shard partition. */
    default List<LootFacts> loot(String player, long cutoff, boolean testShard) {
        return testShard ? List.of() : loot(player, cutoff);
    }

    /** Recorded altar rituals before the cutoff. Blocking: call it off the client thread. */
    default List<LootFacts.AltarRitual> altars(String player, long cutoff) {
        return loot(player, cutoff).stream()
                .filter(LootFacts.AltarRitual.class::isInstance)
                .map(LootFacts.AltarRitual.class::cast)
                .toList();
    }
}
