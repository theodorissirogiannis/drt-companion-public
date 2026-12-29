package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import java.util.Map;

/**
 * The map pack as the lowest layer of the observations: a pack made by the export carries each world's chests, ponds, ores,
 * spawns, elites, NPCs and region samples under {@code <world>/observations/} ({@code PackStore.OBSERVATION_FILES}); the observers
 * read their file for the world, then merge the pack's version underneath ({@code mergeUnder}: what the player observed in game
 * wins, the pack fills the gaps).
 * <p>
 * The pack can appear or change while the game runs (it is read at start, and again when the file is replaced), and an observer
 * may build its world's set before that. So the pack has a {@link #generation()} that moves on every {@link #attach}; each
 * observer remembers the generation it merged ({@link #stale}) and merges again when it moved. Merging only fills gaps, so the order
 * (live first, pack later, or the reverse) gives the same result. Reading the pack is not sampling: none of this looks at
 * "Pause world sampling" or at whether the telemetry is capturing.
 */
public final class PackLayer {

    private static MapPack pack;
    private static long generation;

    /** Makes {@code p} (or null: none) the pack the observers merge from; every observer merges again at its next read. */
    public static synchronized void attach(MapPack p) {
        pack = p;
        generation++;
    }

    /** The attached pack, or null. */
    public static synchronized MapPack current() {
        return pack;
    }

    /** Moves whenever the pack is attached, replaced or removed. */
    public static synchronized long generation() {
        return generation;
    }

    /**
     * The pack's text of a world's observation file, or null (no pack, or the pack has none). The manifest's {@code format} says nothing
     * about the files inside (both of the recorded packs say 1 while their contents differ), so each file is brought up to the current
     * version by its own {@code version} (or legacy {@code format}); the pack itself is never rewritten.
     */
    public static String text(String world, String name) {
        MapPack p = current();
        String text = p == null ? null : p.observation(world, name);
        Schema schema = ObsCategoryList.packFiles().get(name);
        return text == null || schema == null ? text : schema.upgrade(text).text();
    }

    /** True once per pack generation for the world: the caller has to merge the pack in again. Records the generation it answered for. */
    public static synchronized boolean stale(Map<String, Long> merged, String world) {
        Long seen = merged.get(world);
        if (seen != null && seen == generation) return false;
        merged.put(world, generation);
        return true;
    }

    private PackLayer() {}
}
