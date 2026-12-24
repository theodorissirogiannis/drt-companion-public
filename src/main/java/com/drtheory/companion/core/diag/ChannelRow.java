package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.io.Json;

/**
 * A row a feature hands to a {@link Channel}: the facts of the event, not the line that ends up in the file. The Debug
 * module's sink builds the line, the throttles and the dedup from it.
 */
public sealed interface ChannelRow {

    /** A ready row for {@code hud.jsonl} (map clicks, crossbow state, hot zones). */
    record Hud(Json row) implements ChannelRow {}

    /** An action-bar line, cleaned and raw. */
    record ActionBar(String clean, String raw) implements ChannelRow {}

    /** A particle over a vault block. */
    record VaultParticle(String id, int x, int y, int z, String mapped, String currentType) implements ChannelRow {}

    /** The first typed chest particle at a spot, with the block column under it. */
    record ChestProbe(String particle, double x, double y, double z, String type, String block, String column)
            implements ChannelRow {}

    /** A block or state change at a known chest position. */
    record ChestState(
            int x, int y, int z, String oldBlock, String newBlock, String oldState, String newState, boolean ominous)
            implements ChannelRow {}

    /** A tropical fish variant that the fish table does not know. */
    record FishVariant(String variant, double x, double y, double z) implements ChannelRow {}

    /** The JSON object of one map-performance report. */
    record Perf(String json) implements ChannelRow {}
}
