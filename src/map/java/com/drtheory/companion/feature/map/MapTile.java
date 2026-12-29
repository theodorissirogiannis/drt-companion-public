package com.drtheory.companion.feature.map;

/**
 * One tile's CPU image: 512 x 512 ARGB ints (0 = transparent = unknown). Written on the main thread by the scanner;
 * filled by the IO thread while {@link #isReady()} is false (nobody reads or writes it until then). {@link #version()}
 * rises on every change so a GPU copy knows when it is stale; {@link #isDirty()} says it is newer than the disk file.
 */
public final class MapTile {

    public static final int SIZE = TileCoords.TILE;

    private final int[] pixels = new int[SIZE * SIZE];
    private volatile boolean ready, dirty;
    private int version;

    /** Pixels for the IO thread to fill; call {@link #markReady()} afterwards. */
    public int[] rawPixels() {
        return pixels;
    }

    public void markReady() {
        version++;
        ready = true;
    }

    public boolean isReady() {
        return ready;
    }

    public int get(int lx, int lz) {
        return pixels[lz * SIZE + lx];
    }

    /** Sets one pixel (local coordinates 0..511); marks the tile changed only when the colour differs. */
    public void set(int lx, int lz, int argb) {
        int i = lz * SIZE + lx;
        if (pixels[i] == argb) return;
        pixels[i] = argb;
        dirty = true;
        version++;
    }

    public boolean isDirty() {
        return dirty;
    }

    void markDirty() {
        dirty = true;
    }

    /** Version counter: changes whenever pixels change. */
    public int version() {
        return version;
    }

    /** Copy of the pixels for saving; clears the dirty flag (call {@link #markDirty()} if the save fails). */
    int[] snapshotAndClean() {
        dirty = false;
        return pixels.clone();
    }

    /** Read access for the uploader (main thread, only when ready). */
    int[] pixels() {
        return pixels;
    }

    /** Number of non-transparent pixels (tests, debug text). */
    public int known() {
        int n = 0;
        for (int p : pixels) if ((p >>> 24) != 0) n++;
        return n;
    }
}
