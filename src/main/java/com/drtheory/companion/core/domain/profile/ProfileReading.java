package com.drtheory.companion.core.domain.profile;

import com.drtheory.companion.core.domain.Shard;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What one Profile menu page showed, as a core input the reader dispatches.
 *
 * @param page the page
 * @param stats the stat tooltips (overview page)
 * @param nodes the skill nodes (skill tree page)
 * @param trinkets the equipped trinkets (trinkets page)
 * @param classTree the tree the player's class owns ({@code The Rogue}), empty when the page does not say
 * @param shard the shard the Shards page says the player is on, else null
 */
public record ProfileReading(
        Page page,
        List<StatLine> stats,
        List<SkillNode> nodes,
        List<TrinketSlot> trinkets,
        String classTree,
        @Nullable Shard shard) {

    /** The Profile pages the reader takes. */
    public enum Page {
        OVERVIEW,
        SKILL_TREE,
        TRINKETS,
        SHARDS
    }

    /** One trinket slot and the item in it. */
    public record TrinketSlot(String slot, String name) {}

    public ProfileReading {
        stats = List.copyOf(stats);
        nodes = List.copyOf(nodes);
        trinkets = List.copyOf(trinkets);
    }
}
