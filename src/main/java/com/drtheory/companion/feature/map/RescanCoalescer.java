package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Coalesces block-update driven rescans: a chunk that changed is rescanned once, and no sooner than {@code intervalMs} after
 * its last scan, however many updates arrive (a farm, a water flow or a mob breaking blocks sends hundreds a second). Pure (no
 * Minecraft types); chunks are packed ({@link TileCoords#packChunk}).
 */
public final class RescanCoalescer {

    private static final int MAX_TRACKED = 8192;

    private final long intervalMs;
    private final Map<Long, Long> dirty = new HashMap<>(); // chunk -> time of its first unscanned update
    private final Map<Long, Long> lastScan = new HashMap<>();

    public RescanCoalescer(long intervalMs) {
        this.intervalMs = intervalMs;
    }

    /** A block changed in the chunk (an update of an already dirty chunk changes nothing). */
    public void markDirty(long chunk, long nowMs) {
        dirty.putIfAbsent(chunk, nowMs);
    }

    /** The chunk was scanned (by any queue) at {@code nowMs}: its pending update is covered, and the interval starts. */
    public void scanned(long chunk, long nowMs) {
        dirty.remove(chunk);
        if (lastScan.size() >= MAX_TRACKED) lastScan.clear();
        lastScan.put(chunk, nowMs);
    }

    /** The dirty chunks that may be rescanned now (last scan at least the interval ago); they stop being dirty. */
    public List<Long> drain(long nowMs) {
        if (dirty.isEmpty()) return List.of();
        List<Long> out = new ArrayList<>();
        for (Iterator<Map.Entry<Long, Long>> it = dirty.entrySet().iterator(); it.hasNext(); ) {
            long c = it.next().getKey();
            Long last = lastScan.get(c);
            if (last == null || nowMs - last >= intervalMs) {
                out.add(c);
                it.remove();
            }
        }
        return out;
    }

    public int pending() {
        return dirty.size();
    }

    public void clear() {
        dirty.clear();
        lastScan.clear();
    }
}
