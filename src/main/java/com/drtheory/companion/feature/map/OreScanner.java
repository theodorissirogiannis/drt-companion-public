package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.map.obs.OreCluster;
import com.drtheory.companion.feature.map.obs.OreExposure;
import com.drtheory.companion.feature.map.obs.OreTracker;
import com.drtheory.companion.feature.map.obs.OreTypes;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Finds the ore blocks of a loaded chunk for the ore map ({@link com.drtheory.companion.feature.map.obs.OreTracker}). The
 * column passes of {@link CaveScanner} jump over whole sections that are solid, so ore buried in stone is never read by
 * them; instead the section loop they already run asks {@link #sectionHasOre} (a look at the section's block palette,
 * a handful of entries) and only the sections whose palette holds an ore state are walked block by block here. A
 * section without ore in its palette costs a palette check, nothing more; a chunk has about 24 sections and ore
 * sits in a fraction of them. Buried ore is dropped ({@link OreExposure}). Hits are grouped by {@link OreCluster#find} (flood fill around the hits only). Main thread.
 */
final class OreScanner {

    /** Ore type per block state ("" = not an ore); the registry lookup happens once per state. */
    private static final IdentityHashMap<BlockState, String> TYPES = new IdentityHashMap<>();

    /** Block ids ending in {@code _ore} that are not one of DR's ten, reported once each in the debug log. */
    private static final Set<String> UNKNOWN_SEEN = new HashSet<>();

    /** The ore type of a state, or null. */
    static String typeOf(BlockState st) {
        String t = TYPES.get(st);
        if (t == null) {
            String id = BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
            String ty = OreTypes.typeOf(id);
            if (ty == null && id.endsWith("_ore") && UNKNOWN_SEEN.add(id) && DebugStreams.on(Stream.EVENTS))
                DebugLogger.hud(Session.baseRow("unknown_ore_block").put("block", id)); // an ore the map does not know
            t = ty == null ? "" : ty;
            TYPES.put(st, t);
        }
        return t.isEmpty() ? null : t;
    }

    /** Whether the section may hold an ore (palette check; false positives only when the palette is the global one). */
    static boolean sectionHasOre(LevelChunkSection sec) {
        return !sec.hasOnlyAir() && sec.maybeHas(st -> typeOf(st) != null);
    }

    /** Whether a state lets a neighbouring ore be reached: air, no collision shape, or a fluid. */
    private static final IdentityHashMap<BlockState, Boolean> OPEN = new IdentityHashMap<>();

    private static boolean open(BlockState st) {
        Boolean o = OPEN.get(st);
        if (o == null) {
            o = st.isAir()
                    || !st.getFluidState().isEmpty()
                    || st.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                            .isEmpty();
            OPEN.put(st, o);
        }
        return o;
    }

    /** Chunks holding an ore block on their border whose neighbouring chunk was not loaded: rescanned when it is. */
    private static final Set<Long> WAITING = new HashSet<>();

    /** Chunks woken by {@link #wakeNeighbours}, handed to the queues by {@link #flushWakes} after the scanners ran. */
    private static final List<Long> WOKEN = new ArrayList<>();

    /**
     * Marks the chunks waiting for this one (their border ore could not see into it) to scan again; call after a chunk
     * has been scanned. This runs inside the cave / capture scanners' queue loops, so it must not touch their queues
     * (that was a ConcurrentModificationException crash when a capture started): the chunks are queued by
     * {@link #flushWakes} once the loops are done.
     */
    /** Looks at the ore of one chunk only (no tiles): the sections with an ore state in their palette, recorded like a scan's ore. */
    static void rescanChunk(ClientLevel level, LevelChunk chunk, String world) {
        int n = level.getSectionsCount();
        boolean[] has = new boolean[n];
        for (int i = 0; i < n; i++) has[i] = sectionHasOre(chunk.getSection(i));
        OreTracker.record(world, chunk.getPos().x(), chunk.getPos().z(), scan(level, chunk, level.getMinY(), has));
        wakeNeighbours(chunk.getPos().x(), chunk.getPos().z());
    }

    /** Forgets the chunks waiting for a neighbour and the woken ones (they belong to the level that was left). */
    static void clear() {
        WAITING.clear();
        WOKEN.clear();
    }

    /** Whether a chunk's border ore is waiting for an unloaded neighbour (its ore exposure is not resolved yet). */
    public static boolean isWaiting(int cx, int cz) {
        return WAITING.contains(TileCoords.packChunk(cx, cz));
    }

    static void wakeNeighbours(int cx, int cz) {
        if (WAITING.isEmpty()) return;
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] o : d) {
            long k = TileCoords.packChunk(cx + o[0], cz + o[1]);
            if (WAITING.remove(k)) WOKEN.add(k);
        }
    }

    /** Queues the chunks {@link #wakeNeighbours} woke this tick; call from the tick after every scanner has run. */
    static void flushWakes() {
        if (WOKEN.isEmpty()) return;
        for (long k : WOKEN) {
            int cx = TileCoords.chunkX(k), cz = TileCoords.chunkZ(k);
            OreRescans.fresh(cx, cz); // its ore look was waiting for this neighbour
            CaveScanner.enqueueChanged(cx, cz);
            CaptureScanner.enqueue(cx, cz);
        }
        WOKEN.clear();
    }

    /**
     * The ore clusters of the chunk, looking only into the sections flagged in {@code hasOre}. Only exposed ore counts
     * ({@link OreExposure}): each ore block checks its 6 face neighbours in the chunk, and across a chunk border in the
     * neighbouring chunk when it is loaded (not loaded = closed; the chunk is then queued to be scanned again when that
     * one loads). Cost: up to 6 block reads per ore block, nothing for the rest of the section.
     */
    static List<OreCluster> scan(ClientLevel level, LevelChunk chunk, int minY, boolean[] hasOre) {
        List<OreCluster.OreBlock> hits = new ArrayList<>();
        int cx = chunk.getPos().x(), cz = chunk.getPos().z();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        int maxY = level.getMaxY();
        LevelChunk[] side = new LevelChunk[4]; // +x, -x, +z, -z, looked up on first need
        boolean[] looked = new boolean[4];
        boolean[] missing = {false};
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        OreExposure.Neighbours around = (x, y, z) -> {
            if (y < minY || y > maxY) return OreExposure.Cell.UNKNOWN;
            LevelChunk c = chunk;
            if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) {
                int k = x >= x0 + 16 ? 0 : x < x0 ? 1 : z >= z0 + 16 ? 2 : 3;
                if (!looked[k]) {
                    looked[k] = true;
                    side[k] = level.getChunkSource()
                            .getChunk(
                                    cx + (k == 0 ? 1 : k == 1 ? -1 : 0),
                                    cz + (k == 2 ? 1 : k == 3 ? -1 : 0),
                                    ChunkStatus.FULL,
                                    false);
                }
                c = side[k];
                if (c == null) {
                    missing[0] = true;
                    return OreExposure.Cell.UNKNOWN;
                }
            }
            return open(c.getBlockState(pos.set(x, y, z))) ? OreExposure.Cell.OPEN : OreExposure.Cell.CLOSED;
        };
        int[] top = null; // surface top block per column, read only when a hit needs it
        for (int s = 0; s < hasOre.length; s++) {
            if (!hasOre[s]) continue;
            LevelChunkSection sec = chunk.getSection(s);
            int y0 = minY + (s << 4);
            for (int ly = 0; ly < 16; ly++)
                for (int lz = 0; lz < 16; lz++)
                    for (int lx = 0; lx < 16; lx++) {
                        String t = typeOf(sec.getBlockState(lx, ly, lz));
                        if (t == null) continue;
                        int x = x0 + lx, y = y0 + ly, z = z0 + lz;
                        if (!OreExposure.exposed(x, y, z, around)) continue;
                        if (top == null) {
                            top = new int[256];
                            for (int i = 0; i < 256; i++)
                                top[i] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, i & 15, i >> 4) - 1;
                        }
                        hits.add(new OreCluster.OreBlock(x, y, z, t, y >= top[lz * 16 + lx] - 3));
                    }
        }
        if (missing[0]) {
            if (WAITING.size() > 4096) WAITING.clear();
            WAITING.add(TileCoords.packChunk(cx, cz));
        } else {
            WAITING.remove(TileCoords.packChunk(cx, cz));
        }
        return OreCluster.find(cx, cz, hits);
    }

    private OreScanner() {}
}
