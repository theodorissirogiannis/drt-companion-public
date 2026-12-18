package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The order a capture takes its queued chunks in: the farthest from the player first, because those are the ones the game
 * unloads next; a nearby chunk stays loaded and can wait. Pure (no Minecraft types); chunks are packed ({@link TileCoords#packChunk}).
 */
public final class ChunkOrder {

    /** The {@code k} chunks of the queue farthest from chunk (pcx, pcz), farthest first. O(n log k): the queue holds thousands. */
    public static List<Long> farthest(Collection<Long> queue, int pcx, int pcz, int k) {
        if (queue.isEmpty() || k <= 0) return List.of();
        PriorityQueue<long[]> heap = new PriorityQueue<>(
                k + 1, (a, b) -> Long.compare(a[0], b[0])); // min-heap on distance: the nearest of the kept is on top
        for (long c : queue) {
            long dx = TileCoords.chunkX(c) - pcx, dz = TileCoords.chunkZ(c) - pcz, d = dx * dx + dz * dz;
            if (heap.size() < k) heap.add(new long[] {d, c});
            else if (d > heap.peek()[0]) {
                heap.poll();
                heap.add(new long[] {d, c});
            }
        }
        List<long[]> kept = new ArrayList<>(heap);
        kept.sort((a, b) -> Long.compare(b[0], a[0]));
        List<Long> out = new ArrayList<>(kept.size());
        for (long[] e : kept) out.add(e[1]);
        return out;
    }

    private ChunkOrder() {}
}
