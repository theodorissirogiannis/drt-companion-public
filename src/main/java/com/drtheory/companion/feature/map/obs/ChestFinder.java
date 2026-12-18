package com.drtheory.companion.feature.map.obs;

import java.util.Set;

/**
 * Finds the block a chest particle belongs to. DR's loot chests are {@code minecraft:trial_spawner} blocks ({@code
 * minecraft:vault} is accepted as an alias), typed by the particle in the spawner's own block space or just above it (the
 * 26.3 debug log: every particle over a spawner sits at x.5 / z.5, y = block + 0.85). Nothing else is a chest: the many other
 * end_rod / dragon_breath particles are trails behind horses, players and projectiles, at arbitrary positions with no
 * spawner under them, and are ignored. Pure (no Minecraft types).
 */
public final class ChestFinder {

    /** Block ids (without namespace) that are chests. */
    public static final Set<String> BLOCKS = Set.of("trial_spawner", "vault");

    /** The world as the finder sees it. */
    public interface Probe {
        /** Registry id of the block ("minecraft:trial_spawner", "minecraft:air"). */
        String block(int x, int y, int z);
    }

    /** The chest block a particle belongs to. */
    public record Found(int x, int y, int z, String block) {}

    /** Whether a block id is a chest block (trial spawner or vault). */
    public static boolean accepts(String blockId) {
        return blockId != null && BLOCKS.contains(blockId.substring(blockId.indexOf(':') + 1));
    }

    /**
     * The chest at the particle's own block or the block just under it (the same column), or null when there is none (a trail,
     * or a particle over anything else).
     */
    public static Found find(double px, double py, double pz, Probe w) {
        int bx = (int) Math.floor(px), by = (int) Math.floor(py), bz = (int) Math.floor(pz);
        for (int dy = 0; dy >= -1; dy--) {
            String id = w.block(bx, by + dy, bz);
            if (accepts(id)) return new Found(bx, by + dy, bz, id);
        }
        return null;
    }

    private ChestFinder() {}
}
