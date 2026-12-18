package com.drtheory.companion.feature.map;

/**
 * Bounded LRU of {@link ChunkBlocks} for the chunks the scanner filed into the current map world, per layer (surface,
 * cave and the bands near the player; {@value #MAX_CHUNKS} entries in all, about 3 KB each). Entries belong to one
 * world; filing into another world drops the rest, and {@link #get} answers only for the world it holds, so the map
 * never draws one world's blocks over another's tiles. Main thread only.
 */
public final class ChunkBlockCache {

    public static final int MAX_CHUNKS = 3072;

    private record Key(String layer, long chunk) {}

    private static final LruCache<Key, ChunkBlocks> CACHE = new LruCache<>(MAX_CHUNKS, (k, v) -> {});
    private static String world;

    /** Stores the blocks of a chunk scanned into {@code forWorld} / {@code layer}. */
    public static void put(String forWorld, String layer, int cx, int cz, ChunkBlocks blocks) {
        if (!forWorld.equals(world)) {
            CACHE.clear();
            world = forWorld;
        }
        CACHE.put(new Key(layer, TileCoords.packChunk(cx, cz)), blocks);
    }

    /** The blocks of a chunk of {@code ofWorld} / {@code layer}, or null (not scanned, evicted, or another world is cached). */
    public static ChunkBlocks get(String ofWorld, String layer, int cx, int cz) {
        if (ofWorld == null || !ofWorld.equals(world)) return null;
        return CACHE.get(new Key(layer, TileCoords.packChunk(cx, cz)));
    }

    /** Drops one chunk's blocks of a layer (the layer has nothing there any more). */
    public static void remove(String ofWorld, String layer, int cx, int cz) {
        if (ofWorld == null || !ofWorld.equals(world)) return;
        CACHE.remove(new Key(layer, TileCoords.packChunk(cx, cz)));
    }

    public static void clear() {
        CACHE.clear();
        world = null;
    }

    private ChunkBlockCache() {}
}
