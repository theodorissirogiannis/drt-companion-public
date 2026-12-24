package com.drtheory.companion.feature.map;

/**
 * Block / chunk / tile coordinate maths, pure and negative-safe (floor division, never truncation). A tile is
 * {@value #TILE} x {@value #TILE} blocks = 32 x 32 chunks, 1 pixel per block.
 */
public final class TileCoords {

    public static final int TILE = 512;
    public static final int CHUNKS_PER_TILE = TILE / 16;

    /** Tile index of a block coordinate: floor(b / 512). */
    public static int tile(int block) {
        return Math.floorDiv(block, TILE);
    }

    /** Pixel offset (0..511) of a block coordinate inside its tile. */
    public static int local(int block) {
        return Math.floorMod(block, TILE);
    }

    /** Tile index of a chunk coordinate: floor(chunk / 32). */
    public static int tileOfChunk(int chunk) {
        return Math.floorDiv(chunk, CHUNKS_PER_TILE);
    }

    /** Pixel offset (0, 16 ... 496) of a chunk's first column inside its tile. */
    public static int chunkLocal(int chunk) {
        return Math.floorMod(chunk, CHUNKS_PER_TILE) * 16;
    }

    /** First block coordinate of a tile. */
    public static int tileOrigin(int tile) {
        return tile * TILE;
    }

    public static long packChunk(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public static int chunkX(long packed) {
        return (int) (packed >> 32);
    }

    public static int chunkZ(long packed) {
        return (int) packed;
    }

    private TileCoords() {}
}
