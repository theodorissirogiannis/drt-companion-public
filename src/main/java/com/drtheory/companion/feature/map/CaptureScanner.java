package com.drtheory.companion.feature.map;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Scans every chunk the client loads into the running capture of the current world: the surface, the cave layer and every
 * band of the world with a floor ({@link CaveScanner#scanForCapture}), whatever the "Map caves" setting says and whether
 * the player is underground or not. Each scan is written to the capture and to live ({@link CaveScanner#write}).
 * <p>
 * Cost and sharing: a capture scan is a surface scan plus about 25 band passes over the chunk's columns, so it costs many
 * times a live surface scan (a few ms per chunk, not measured in game yet). It has its own queue and its own time budget
 * (what is left of the shared tick budget {@link ScanBudget}, {@value #CATCHUP_FACTOR} times that while more than {@value #CATCHUP_AT} chunks wait),
 * used after the live surface and cave queues within the same tick, and at least one chunk goes through every tick, so
 * it can neither starve nor starve the live scan (which keeps its 2 ms). Nothing is dropped: a queue longer than
 * {@value #BEHIND_AT} shows as "behind" in the capture status; only chunks the game unloaded before their turn are lost,
 * and they are counted ({@link CaptureSession#missed}). Main thread only.
 */
public final class CaptureScanner {

    /** While more than {@value #CATCHUP_AT} chunks wait the budget grows by this factor (the capture falls behind otherwise). */
    public static final double CATCHUP_FACTOR = 1.5;

    public static final int CATCHUP_AT = 512, BEHIND_AT = 2048;
    private static final int MAX_PENDING = 4;

    private static final LinkedHashSet<Long> QUEUE = new LinkedHashSet<>();
    private static final Map<Long, CaveScanner.Scanned> PENDING = new HashMap<>();

    /** A chunk loaded (or changed); queued only while some capture is scanning. */
    public static void enqueue(int cx, int cz) {
        if (Captures.anyActive()) QUEUE.add(TileCoords.packChunk(cx, cz));
    }

    public static void clear() {
        QUEUE.clear();
        PENDING.clear();
    }

    public static int queued() {
        return QUEUE.size();
    }

    /** Queues the loaded chunks within {@code radius} of the player, nearest first. */
    public static void enqueueAround(ClientLevel level, int pcx, int pcz, int radius) {
        if (!Captures.anyActive()) return;
        for (int r = 0; r <= radius; r++) { // square rings: nearest first
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    if (level.getChunkSource().getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, false) != null)
                        QUEUE.add(TileCoords.packChunk(pcx + dx, pcz + dz));
                }
            }
        }
    }

    /**
     * Scans queued chunks into the active capture of {@code world} within the budget; with no active capture the queue is
     * emptied (it was filled while the world was unknown, or for another world).
     */
    public static void process(ClientLevel level, String world, TileStore live, long budgetNanos) {
        CaptureSession cap = Captures.active(world);
        if (cap == null) {
            if (!QUEUE.isEmpty() || !PENDING.isEmpty()) clear();
            return;
        }
        if (QUEUE.isEmpty()) return;
        long start = System.nanoTime();
        int[] range = CaptureBands.range(level.getMinY(), level.getMaxY());
        long all = ScanRules.captureNeeded(range[0], range[1]);
        long budget = QUEUE.size() > CATCHUP_AT ? (long) (budgetNanos * CATCHUP_FACTOR) : budgetNanos;
        var player = Minecraft.getInstance().player;
        int pcx = player == null ? 0 : player.getBlockX() >> 4, pcz = player == null ? 0 : player.getBlockZ() >> 4;
        for (long packed : ChunkOrder.farthest(QUEUE, pcx, pcz, 64)) { // the farthest first: those unload next
            int cx = TileCoords.chunkX(packed), cz = TileCoords.chunkZ(packed);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) { // unloaded before its turn: counted once, scanned after all if it loads again
                QUEUE.remove(packed);
                PENDING.remove(packed);
                cap.recordMissed(packed);
                continue;
            }
            if (PENDING.get(packed) == null
                    && cap.done().has(packed, all)) { // scanned completely in this capture: once is enough
                QUEUE.remove(packed);
                MapPerf.count(MapPerf.Count.SKIPPED_DONE);
                continue;
            }
            CaveScanner.Scanned s = PENDING.get(packed);
            if (s == null) {
                s = CaveScanner.scanForCapture(level, chunk, world);
                if (PENDING.size() >= MAX_PENDING) PENDING.clear();
            }
            if (!CaveScanner.write(List.of(cap.store(), live), world, cx, cz, s, false)) { // a tile is still loading
                PENDING.put(packed, s);
                if (System.nanoTime() - start >= budget) break;
                continue;
            }
            PENDING.remove(packed);
            QUEUE.remove(packed);
            cap.record(cx, cz, CaveScanner.writtenLayers(s));
            MapPerf.count(MapPerf.Count.SCANNED);
            boolean north = level.getChunkSource().getChunk(cx, cz - 1, ChunkStatus.FULL, false) != null;
            boolean west = level.getChunkSource().getChunk(cx - 1, cz, ChunkStatus.FULL, false) != null;
            if (ScanRules.surfaceComplete(north, west)
                    && ScanRules.layersComplete(
                            OreScanner.isWaiting(cx, cz), chunk.getSections().length, level.getSectionsCount()))
                cap.done().add(packed, all); // else a neighbour's load queues it again
            if (System.nanoTime() - start >= budget) break;
        }
    }

    private CaptureScanner() {}
}
