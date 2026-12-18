package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.map.obs.OreTracker;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Turns loaded chunks into map pixels. Chunks are queued by {@code ClientChunkEvents.CHUNK_LOAD} and by block changes
 * (ClientLevelMixin -> {@link #onBlockChanged}); {@link #process} drains the queue on the client tick within a time
 * budget ({@link #budgetNanos}, at least one chunk per tick so it can't starve). A queued chunk whose tile is still
 * loading from disk stays queued and is retried next tick.
 * <p>
 * Per column (surface layer): top block from the WORLD_SURFACE heightmap; air and walk-through blocks (grass, flowers)
 * are stepped through to the block below (leaves stay); water shows its bed blended with the water colour by depth;
 * land is hillshaded against the north and west neighbour columns (previous row / column, or the neighbouring chunk
 * when loaded; unknown = no shading). Block colours come from {@link BlockTextures}, grading from {@link MapPalette}.
 * Each scanned chunk also leaves its block states, heights and tints in {@link ChunkBlockCache} for the map's close zoom.
 * The cave and height-band layers are {@link CaveScanner}'s; it runs after the surface queue within the same budget.
 * Main thread only.
 */
public final class ChunkScanner {

    public static final String LAYER_SURFACE = MapLayers.SURFACE;
    /** Time budget per client tick: {@code map.scan.budgetMs} (default 2 ms). */
    public static long budgetNanos() {
        return Math.max(1, Settings.MAP_SCAN_BUDGET_MS.get()) * 1_000_000L;
    }

    private static final int MAX_EXAMINED = 64, MAX_SKIPPED = 1024;

    private static final LinkedHashSet<Long> QUEUE = new LinkedHashSet<>();

    /** Guild village chunks whose blocks changed (a tier upgrade rebuilds the village): scanned again, at most once every 2 s each. */
    private static final RescanCoalescer VILLAGE_DIRTY = new RescanCoalescer(2000L);

    public static void enqueue(int cx, int cz) {
        QUEUE.add(TileCoords.packChunk(cx, cz));
        CaveScanner.enqueue(cx, cz);
        CaptureScanner.enqueue(cx, cz);
    }

    public static void clear() {
        QUEUE.clear();
        VILLAGE_DIRTY.clear();
        BLOCKS.clear();
        OreRescans.clear();
        OreScanner.clear();
        CaveScanner.clear();
        CaptureScanner.clear();
    }

    public static int queued() {
        return QUEUE.size();
    }

    /**
     * A block changed in the loaded world. The server's blocks do not change under the map, so this never queues a tile
     * rescan (a scanned chunk stays scanned, {@link ScanDone}). The one thing that does change is Dungeon Realms' ore (mined,
     * and back later): a changed ore block asks for an ore-only look at its chunk, coalesced to one a second ({@link OreRescans}).
     */
    public static void onBlockChanged(ClientLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
        String was = OreScanner.typeOf(oldState), is = OreScanner.typeOf(newState);
        // (the world is the old level's until the guard resets it on the tick after a level change: only count blocks
        // of the level it was resolved in)
        boolean sameLevel = level.dimension().identifier().toString().equals(MapModule.worldDimension());
        if (sameLevel && ScanRules.oreBroken(was, is))
            OreTracker.oreMined(
                    MapModule.observedWorld(), was, pos.getX(), pos.getY(), pos.getZ()); // the vein's "Mined" count
        if (sameLevel && ScanRules.villageRescan(MapModule.observedWorld()))
            VILLAGE_DIRTY.markDirty(TileCoords.packChunk(pos.getX() >> 4, pos.getZ() >> 4), System.currentTimeMillis());
        if (!ScanRules.oreRescan(was != null, is != null)) return;
        OreRescans.mark(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** Chunks whose close-zoom block detail is wanted (visible at close zoom, none cached): filled one a tick under the budget. */
    private static final LinkedHashSet<Long> BLOCKS = new LinkedHashSet<>();

    /** The fullscreen map at close zoom shows this chunk but has no block detail for it (it was skipped as done): fill it lazily. */
    public static void requestBlocks(int cx, int cz) {
        if (BLOCKS.size() < 64) BLOCKS.add(TileCoords.packChunk(cx, cz));
    }

    /** Queues every loaded chunk within {@code radius} chunks of the player (after the map world changed). */
    public static void enqueueAround(ClientLevel level, int pcx, int pcz, int radius) {
        for (int dz = -radius; dz <= radius; dz++)
            for (int dx = -radius; dx <= radius; dx++)
                if (level.getChunkSource().getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, false) != null)
                    enqueue(pcx + dx, pcz + dz);
    }

    /**
     * Scans queued chunks into the world's surface tiles until the time budget is spent, then spends what is left of the
     * budget on the underground queue ({@link CaveScanner}, lower priority).
     */
    public static void process(ClientLevel level, String world, TileStore store) {
        long start = System.nanoTime();
        if (VILLAGE_DIRTY.pending() > 0) {
            for (long c : VILLAGE_DIRTY.drain(System.currentTimeMillis())) {
                if (ScanRules.villageRescan(world)) QUEUE.add(c);
                VILLAGE_DIRTY.scanned(c, System.currentTimeMillis());
            }
        }
        OreRescans.process(level, world);
        processSurface(level, world, store, start);
        processBlocks(level, world, start);
        long afterSurface = System.nanoTime();
        MapPerf.record(MapPerf.Sub.SURFACE, afterSurface - start);
        CaveScanner.process(level, world, store, start);
        MapPerf.record(MapPerf.Sub.CAVE_BAND, System.nanoTime() - afterSurface);
    }

    /** A newly loaded chunk without the ORE bit gets the ore-only look, on the surface too (the cave scan is gated by the cave mode, ore is not). */
    private static void freshOre(ScanDone done, long packed, int cx, int cz) {
        if (ScanRules.freshOreWanted(OreTracker.recording(), done, packed)) OreRescans.fresh(cx, cz);
    }

    /** The lazy close-zoom block fill: one chunk a tick, only while budget is left; the pixels of that pass are dropped (the tile is done). */
    private static void processBlocks(ClientLevel level, String world, long start) {
        if (BLOCKS.isEmpty() || System.nanoTime() - start >= budgetNanos()) return;
        Iterator<Long> it = BLOCKS.iterator();
        long packed = it.next();
        it.remove();
        int cx = TileCoords.chunkX(packed), cz = TileCoords.chunkZ(packed);
        LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null || ChunkBlockCache.get(world, LAYER_SURFACE, cx, cz) != null) return;
        scanColumns(level, chunk, world);
    }

    private static void processSurface(ClientLevel level, String world, TileStore store, long start) {
        if (QUEUE.isEmpty()) return;
        if (!ScanRules.liveScanWanted(Captures.active(world)
                != null)) { // the capture scans these chunks and writes them into the live tiles too: no second scan
            QUEUE.clear();
            return;
        }
        int examined = 0, skipped = 0;
        ScanDone done = ScanStore.get(world);
        Iterator<Long> it = QUEUE.iterator();
        while (it.hasNext() && examined < MAX_EXAMINED && skipped < MAX_SKIPPED) {
            long packed = it.next();
            int cx = TileCoords.chunkX(packed), cz = TileCoords.chunkZ(packed);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) {
                it.remove();
                continue;
            }
            if (ScanRules.surfaceDoneCounts(world)
                    && done.has(
                            packed,
                            ScanDone.SURFACE)) { // scanned completely before: the server's blocks do not change (a
                // guild village's do)
                it.remove();
                skipped++;
                MapPerf.count(MapPerf.Count.SKIPPED_DONE);
                scanned(chunk); // spawners are still found with the chunk
                freshOre(done, packed, cx, cz);
                continue;
            }
            examined++;
            MapTile tile = store.get(
                    new TileKey(world, LAYER_SURFACE, TileCoords.tileOfChunk(cx), TileCoords.tileOfChunk(cz)));
            if (!tile.isReady()) continue; // retry next tick
            it.remove();
            scan(level, chunk, tile, world);
            MapPerf.count(MapPerf.Count.SCANNED);
            boolean north = level.getChunkSource().getChunk(cx, cz - 1, ChunkStatus.FULL, false) != null;
            boolean west = level.getChunkSource().getChunk(cx - 1, cz, ChunkStatus.FULL, false) != null;
            if (ScanRules.surfaceComplete(north, west))
                done.add(packed, ScanDone.SURFACE); // else it is scanned again when a neighbour loads
            freshOre(done, packed, cx, cz);
            if (System.nanoTime() - start >= budgetNanos()) break;
        }
    }

    /**
     * What one column looks like: valid, surface height {@code y} (water top for water), the block whose colour counts
     * (land: the top block after stepping through air / plants; water: the bed) and the water depth in blocks (0 = land).
     */
    private static final class Col {
        boolean valid;
        int y, depth;
        BlockState state;
        int bedY;
    }

    private static void scan(ClientLevel level, LevelChunk chunk, MapTile tile, String world) {
        int[] argb = scanColumns(level, chunk, world);
        int ox = TileCoords.chunkLocal(chunk.getPos().x()),
                oz = TileCoords.chunkLocal(chunk.getPos().z());
        for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) tile.set(ox + lx, oz + lz, argb[lz * 16 + lx]);
    }

    private static final List<Consumer<LevelChunk>> CHUNK_LISTENERS = new CopyOnWriteArrayList<>();

    /** Calls {@code listener} for every chunk the map scans (once per scan, also for a chunk scanned before), on the main thread, in registration order. */
    public static void onChunk(Consumer<LevelChunk> listener) {
        CHUNK_LISTENERS.add(listener);
    }

    /** How many chunk listeners are registered (the wiring test). */
    public static int chunkListeners() {
        return CHUNK_LISTENERS.size();
    }

    private static void scanned(LevelChunk chunk) {
        for (Consumer<LevelChunk> l : CHUNK_LISTENERS) l.accept(chunk);
    }

    /**
     * The surface pixels of one chunk (256 ARGB, row-major, 0 = nothing to show); also files the chunk's close-zoom blocks
     * in {@link ChunkBlockCache}. Shared by the live queue and by capture ({@link CaptureScanner}).
     */
    static int[] scanColumns(ClientLevel level, LevelChunk chunk, String world) {
        scanned(chunk); // DR loot chests are vault blocks: found with the chunk
        ChunkBlocks blocks = new ChunkBlocks();
        int[] out = new int[256];
        int cx = chunk.getPos().x(), cz = chunk.getPos().z();
        int minY = level.getMinY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Col col = new Col();
        int[] northY = new int[16], westY = new int[16];
        boolean[] northKnown = new boolean[16], westKnown = new boolean[16];
        LevelChunk north = level.getChunkSource().getChunk(cx, cz - 1, ChunkStatus.FULL, false);
        if (north != null) {
            for (int lx = 0; lx < 16; lx++) {
                column(north, lx, 15, minY, pos, col);
                northKnown[lx] = col.valid;
                northY[lx] = col.y;
            }
        }
        LevelChunk west = level.getChunkSource().getChunk(cx - 1, cz, ChunkStatus.FULL, false);
        if (west != null) {
            for (int lz = 0; lz < 16; lz++) {
                column(west, 15, lz, minY, pos, col);
                westKnown[lz] = col.valid;
                westY[lz] = col.y;
            }
        }
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                column(chunk, lx, lz, minY, pos, col);
                int argb = 0; // transparent = nothing to show
                int wx = chunk.getPos().getMinBlockX() + lx, wz = chunk.getPos().getMinBlockZ() + lz;
                if (col.valid) {
                    if (col.depth > 0) {
                        blocks.setOther(lz * 16 + lx, col.y);
                        int bed = col.bedY >= minY
                                ? BlockTextures.color(
                                        col.state,
                                        level,
                                        pos.set(wx, col.bedY, wz),
                                        col.state.getMapColor(chunk, pos).col)
                                : 0x101820;
                        argb = MapPalette.waterOverBed(
                                bed, BlockTextures.waterColor(level, pos.set(wx, col.y, wz)), col.depth);
                    } else {
                        BlockTextures.Top top = BlockTextures.top(col.state);
                        pos.set(wx, col.y, wz);
                        int tintMul = BlockTextures.tintMultiplier(top, col.state, level, pos);
                        int rgb = BlockTextures.colorFor(top, tintMul, col.state.getMapColor(chunk, pos).col);
                        int dN = northKnown[lx] ? col.y - northY[lx] : 0, dW = westKnown[lz] ? col.y - westY[lz] : 0;
                        argb = MapPalette.land(rgb, dN, dW);
                        if (top.sprite() != null)
                            blocks.setLand(lz * 16 + lx, col.state, col.y, tintMul, MapPalette.lightFactor(dN, dW));
                        else blocks.setOther(lz * 16 + lx, col.y);
                    }
                }
                out[lz * 16 + lx] = argb;
                northY[lx] = col.y;
                northKnown[lx] = col.valid;
                westY[lz] = col.y; // the next column in this row looks back at this one
                westKnown[lz] = col.valid;
            }
        }
        ChunkBlockCache.put(world, LAYER_SURFACE, cx, cz, blocks);
        return out;
    }

    /** Reads one column (chunk-local lx, lz) into {@code out}. */
    private static void column(LevelChunk chunk, int lx, int lz, int minY, BlockPos.MutableBlockPos pos, Col out) {
        int wx = chunk.getPos().getMinBlockX() + lx, wz = chunk.getPos().getMinBlockZ() + lz;
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz)
                - 1; // heightmap = first free block, top block is one below
        BlockState st = null;
        while (y >= minY) {
            st = chunk.getBlockState(pos.set(wx, y, wz));
            // Air, and blocks you walk through (grass, flowers, torches ...) show the block under them; water and
            // anything solid (leaves included) stops the search.
            if (st.getFluidState().is(FluidTags.WATER)) break;
            if (!st.isAir() && !st.getCollisionShape(chunk, pos).isEmpty()) break;
            if (!st.isAir() && !st.getFluidState().isEmpty()) break; // lava
            y--;
        }
        out.y = y;
        out.valid = y >= minY;
        out.depth = 0;
        out.state = st;
        if (!out.valid) return;
        if (st.getFluidState().is(FluidTags.WATER)) {
            int depth = 1, yy = y;
            while (depth < MapPalette.WATER_DEPTH_FULL + 2
                    && yy - 1 >= minY
                    && chunk.getBlockState(pos.set(wx, yy - 1, wz))
                            .getFluidState()
                            .is(FluidTags.WATER)) {
                depth++;
                yy--;
            }
            out.depth = depth;
            out.bedY = yy - 1;
            out.state = out.bedY >= minY ? chunk.getBlockState(pos.set(wx, out.bedY, wz)) : st;
            if (out.bedY >= minY && out.state.getFluidState().is(FluidTags.WATER))
                out.bedY = minY - 1; // deeper than we look: all water
        }
    }

    private ChunkScanner() {}
}
