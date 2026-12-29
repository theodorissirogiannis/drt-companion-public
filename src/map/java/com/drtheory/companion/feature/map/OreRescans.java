package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Ore-only rescans: Dungeon Realms' ores really are mined and come back, so a changed ore block asks for another look at the ore
 * of its chunk (never at the tiles). Coalesced to one look per chunk per second ({@link RescanCoalescer}) and one chunk per tick.
 * Main thread.
 */
final class OreRescans {

    private static final RescanCoalescer COALESCER = new RescanCoalescer(1000L);
    private static final ArrayDeque<Long> READY = new ArrayDeque<>();

    /** Newly loaded chunks that have not had the ore pass yet. */
    private static final LinkedHashSet<Long> FRESH = new LinkedHashSet<>();

    private static final long FRESH_NANOS = 1_000_000L;

    static void fresh(int cx, int cz) {
        if (FRESH.size() < 4096) FRESH.add(TileCoords.packChunk(cx, cz));
    }

    static void mark(int cx, int cz) {
        if (OreLayer.recording()) COALESCER.markDirty(TileCoords.packChunk(cx, cz), System.currentTimeMillis());
    }

    static void clear() {
        COALESCER.clear();
        READY.clear();
        FRESH.clear();
    }

    /** Ore-only looks at fresh chunks under about a millisecond a tick (at least one); a chunk whose border ore waits for a neighbour stays unmarked. */
    private static void processFresh(ClientLevel level, String world) {
        ScanDone done = ScanStore.get(world);
        long t0 = System.nanoTime();
        boolean first = true;
        while (!FRESH.isEmpty() && (first || System.nanoTime() - t0 < FRESH_NANOS)) {
            first = false;
            Iterator<Long> it = FRESH.iterator();
            long c = it.next();
            it.remove();
            int cx = TileCoords.chunkX(c), cz = TileCoords.chunkZ(c);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null || done.has(c, ScanDone.ORE) || !OreLayer.recording()) continue;
            long t = Perf.start();
            OreScanner.rescanChunk(level, chunk, world);
            Perf.end(MapPerfKeys.ORE, t);
            if (!OreScanner.isWaiting(cx, cz)) done.add(c, ScanDone.ORE);
        }
    }

    static void process(ClientLevel level, String world) {
        if (!FRESH.isEmpty()) processFresh(level, world);
        if (COALESCER.pending() == 0 && READY.isEmpty()) return;
        for (long c : COALESCER.drain(System.currentTimeMillis())) READY.add(c);
        Long c = READY.poll();
        if (c == null) return;
        LevelChunk chunk =
                level.getChunkSource().getChunk(TileCoords.chunkX(c), TileCoords.chunkZ(c), ChunkStatus.FULL, false);
        if (chunk == null) return;
        long t = Perf.start();
        OreScanner.rescanChunk(level, chunk, world);
        COALESCER.scanned(c, System.currentTimeMillis());
        Perf.end(MapPerfKeys.ORE, t);
    }

    private OreRescans() {}
}
