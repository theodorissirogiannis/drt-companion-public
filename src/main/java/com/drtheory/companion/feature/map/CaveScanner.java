package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.map.obs.OreTracker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The underground layers ({@link MapLayers#CAVE} and the {@code band_<n>} slices), scanned from the same loaded chunks as
 * the surface but from a separate, lower-priority queue that shares {@link ChunkScanner#budgetNanos}.
 * <p>
 * One pass per column ({@link ColumnAnalysis}) yields the cave floor and, for every band in the window of
 * {@link #BAND_RADIUS} bands around the player's band at scan time, what a look straight down from the band's ceiling
 * sees: a wall (solid ceiling), a floor of any depth, or nothing. The column is read lazily from the chunk's section
 * palettes: sections that are all air or all solid are answered from the palette and jumped over, so only mixed sections
 * cost block reads. No light is used anywhere, so a cavern with sky light in it is read like any other.
 * <p>
 * Pixels: the floor block's texture colour, hillshaded against the north / west column of the same layer inside the chunk
 * (nothing across chunk borders) and darkened by its depth below the roof / the slice's ceiling ({@link MapPalette#cave});
 * water is drawn over its bed like the surface layer does; wall columns are flat rock ({@link MapPalette#wall}). A layer with nothing in a chunk writes transparent pixels only into tiles that already
 * exist, so empty bands don't create tiles. Close-zoom block data is kept for the cave and the bands within 1 of the
 * player's.
 * <p>
 * Ore spots ride along: {@link #scanLayers} flags the sections whose palette holds an ore state while it summarises
 * them and {@link OreScanner} walks only those ({@link com.drtheory.companion.feature.map.obs.OreTracker}); live scans and
 * capture scans both do this, surface-only scans do not.
 * <p>
 * Gate: {@link MapModule} calls {@link #setContext} every tick (mode / underground / world decide {@code enabled}); with
 * it off nothing is queued and queued chunks are dropped. A block change re-queues a chunk no sooner than
 * {@value #RESCAN_MS} ms after its last scan. Main thread only.
 */
public final class CaveScanner {

    /** Bands kept on each side of the player's band. */
    public static final int BAND_RADIUS = 3;
    /** Bands (around the player) whose block sprites stay in the close-zoom cache. */
    private static final int SPRITE_RADIUS = 1;

    private static final long RESCAN_MS = 3000L;
    private static final int MAX_PENDING = 8;

    /** Chunk -> not before (ms). */
    private static final LinkedHashMap<Long, Long> QUEUE = new LinkedHashMap<>();

    private static final Map<Long, Long> LAST_SCAN = new HashMap<>();
    private static final Map<Long, Scanned> PENDING = new HashMap<>();
    private static final IdentityHashMap<BlockState, Integer> KINDS = new IdentityHashMap<>();
    private static boolean enabled;
    private static int playerBand;
    private static int starved;

    /** What one chunk scan produced: per layer, its pixels (256, row-major) and close-zoom blocks. */
    static final class Scanned {
        final List<String> layers = new ArrayList<>();
        final List<int[]> argb = new ArrayList<>();
        final List<ChunkBlocks> blocks = new ArrayList<>(); // null = keep none
        /** The band window scanned and whether ore was recorded: what the scan did, for {@link ScanDone}. */
        int lo, hi;

        boolean ores;
    }

    public static void setContext(boolean on, int band) {
        enabled = on;
        playerBand = band;
        if (!on) clear();
    }

    public static boolean enabled() {
        return enabled;
    }

    public static void clear() {
        QUEUE.clear();
        PENDING.clear();
    }

    public static int queued() {
        return QUEUE.size();
    }

    public static void enqueue(int cx, int cz) {
        if (enabled) QUEUE.putIfAbsent(TileCoords.packChunk(cx, cz), 0L);
    }

    /** A block changed in a chunk: scan it again, but not within {@value #RESCAN_MS} ms of its last scan. */
    public static void enqueueChanged(int cx, int cz) {
        if (!enabled) return;
        long key = TileCoords.packChunk(cx, cz);
        Long last = LAST_SCAN.get(key);
        QUEUE.putIfAbsent(key, last == null ? 0L : last + RESCAN_MS);
    }

    /** Queues the loaded chunks within {@code radius} of the player, nearest first. */
    public static void enqueueAround(ClientLevel level, int pcx, int pcz, int radius) {
        if (!enabled) return;
        List<long[]> found = new ArrayList<>();
        for (int dz = -radius; dz <= radius; dz++)
            for (int dx = -radius; dx <= radius; dx++)
                if (level.getChunkSource().getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, false) != null)
                    found.add(new long[] {pcx + dx, pcz + dz, (long) dx * dx + (long) dz * dz});
        found.sort((a, b) -> Long.compare(a[2], b[2]));
        for (long[] c : found) {
            long key = TileCoords.packChunk((int) c[0], (int) c[1]);
            QUEUE.remove(key); // re-insert so the nearest end up first
            QUEUE.put(key, 0L);
        }
    }

    /**
     * Scans queued chunks while the shared budget (measured from {@code startNanos}) allows. A chunk scan is not
     * interruptible, and one can cost more than the whole budget, so when the surface used it up one underground chunk
     * still goes through every other tick.
     */
    public static void process(ClientLevel level, String world, TileStore store, long startNanos) {
        if (!enabled || QUEUE.isEmpty()) return;
        if (!ScanRules.liveScanWanted(
                Captures.active(world) != null)) { // the capture scans every layer of these chunks itself
            QUEUE.clear();
            PENDING.clear();
            return;
        }
        long now = System.currentTimeMillis();
        int examined = 0;
        boolean scannedAny = false;
        ScanDone done = ScanStore.get(world);
        int lo = Math.max(playerBand - BAND_RADIUS, MapLayers.bandOf(level.getMinY())),
                hi = Math.min(playerBand + BAND_RADIUS, MapLayers.bandOf(level.getMaxY()));
        Iterator<Map.Entry<Long, Long>> it = QUEUE.entrySet().iterator();
        while (it.hasNext() && examined++ < 64) {
            boolean overBudget = System.nanoTime() - startNanos >= ChunkScanner.budgetNanos();
            if (overBudget && (scannedAny || ++starved < 2)) break;
            Map.Entry<Long, Long> e = it.next();
            if (e.getValue() > now) continue;
            long packed = e.getKey();
            int cx = TileCoords.chunkX(packed), cz = TileCoords.chunkZ(packed);
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) {
                it.remove();
                PENDING.remove(packed);
                continue;
            }
            if (PENDING.get(packed) == null
                    && done.has(
                            packed,
                            ScanRules.caveNeeded(
                                    lo, hi, OreTracker.recording()))) { // everything this scan would do is done
                it.remove();
                MapPerf.count(MapPerf.Count.SKIPPED_DONE);
                continue;
            }
            Scanned s = PENDING.get(packed);
            if (s == null) {
                s = scan(level, chunk, world);
                if (PENDING.size() >= MAX_PENDING) PENDING.clear();
            }
            if (!write(List.of(store), world, cx, cz, s, true)) {
                PENDING.put(packed, s);
                continue;
            } // a tile is still loading
            PENDING.remove(packed);
            LAST_SCAN.put(packed, now);
            it.remove();
            MapPerf.count(MapPerf.Count.SCANNED);
            if (ScanRules.layersComplete(
                    s.ores && OreScanner.isWaiting(cx, cz), chunk.getSections().length, level.getSectionsCount()))
                done.add(
                        packed,
                        ScanRules.caveNeeded(s.lo, s.hi, s.ores)); // else it is scanned again when the neighbour loads
            scannedAny = true;
            starved = 0;
        }
        if (LAST_SCAN.size() > 8192) LAST_SCAN.clear();
    }

    // ------------------------------------------------------------------ scanning

    /** How a state counts in a column: air-like (air, walk-through, leaves), solid (has a collision shape) or fluid. */
    static int kindOf(BlockState st) {
        Integer k = KINDS.get(st);
        if (k == null) {
            int v;
            if (st.isAir() || st.is(BlockTags.LEAVES)) v = ColumnAnalysis.AIR;
            else if (!st.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    .isEmpty()) v = ColumnAnalysis.SOLID;
            else if (!st.getFluidState().isEmpty()) v = ColumnAnalysis.FLUID;
            else v = ColumnAnalysis.AIR;
            k = v;
            KINDS.put(st, k);
        }
        return k;
    }

    private static final IdentityHashMap<BlockState, Boolean> NATURAL = new IdentityHashMap<>();

    /** Whether a state is natural terrain by registry id ({@link NaturalBlocks}); cached per state. */
    static boolean naturalState(BlockState st) {
        Boolean n = NATURAL.get(st);
        if (n == null) {
            n = NaturalBlocks.isNatural(
                    BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString());
            NATURAL.put(st, n);
        }
        return n;
    }

    private static final int ALL_AIR = 0, ALL_SOLID = 1, MIXED = 2;

    /** One chunk's column reader: section summaries from the palettes, single blocks on demand. */
    private static final class ChunkColumn implements ColumnAnalysis.Column {
        final LevelChunk chunk;
        final int minY;
        final byte[] summary;
        /** Sections whose palette holds an ore state (only filled when ores are being recorded). */
        final boolean[] oreSection;

        int lx, lz, topY;
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

        ChunkColumn(ClientLevel level, LevelChunk chunk, boolean ores) {
            this.chunk = chunk;
            this.minY = level.getMinY();
            int n = level.getSectionsCount();
            summary = new byte[n];
            oreSection = new boolean[n];
            for (int i = 0; i < n; i++) {
                LevelChunkSection sec = chunk.getSection(i);
                if (ores) oreSection[i] = OreScanner.sectionHasOre(sec);
                if (sec.hasOnlyAir() || !sec.maybeHas(st -> kindOf(st) != ColumnAnalysis.AIR)) summary[i] = ALL_AIR;
                else if (!sec.maybeHas(st -> kindOf(st) != ColumnAnalysis.SOLID)) summary[i] = ALL_SOLID;
                else summary[i] = MIXED;
            }
        }

        void at(int lx, int lz) {
            this.lx = lx;
            this.lz = lz;
            topY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz) - 1;
        }

        @Override
        public int kind(int y) {
            if (y > topY) return ColumnAnalysis.AIR;
            int s = (y - minY) >> 4;
            if (summary[s] == ALL_AIR) return ColumnAnalysis.AIR;
            if (summary[s] == ALL_SOLID) return ColumnAnalysis.SOLID;
            return kindOf(chunk.getSection(s).getBlockState(lx, y & 15, lz));
        }

        @Override
        public boolean natural(int y) {
            BlockState st = chunk.getBlockState(probe.set(
                    chunk.getPos().getMinBlockX() + lx, y, chunk.getPos().getMinBlockZ() + lz));
            return naturalState(st);
        }

        @Override
        public int uniform(int y) {
            if (y > topY) return ColumnAnalysis.AIR;
            byte k = summary[(y - minY) >> 4];
            return k == ALL_AIR ? ColumnAnalysis.AIR : k == ALL_SOLID ? ColumnAnalysis.SOLID : -1;
        }
    }

    private static Scanned scan(ClientLevel level, LevelChunk chunk, String world) {
        int minY = level.getMinY();
        int lo = Math.max(playerBand - BAND_RADIUS, MapLayers.bandOf(minY)),
                hi = Math.min(playerBand + BAND_RADIUS, MapLayers.bandOf(level.getMaxY()));
        return scanLayers(level, chunk, world, lo, hi, false);
    }

    /**
     * Capture's scan of one chunk: the surface, the cave layer and every band of the world that has a floor in this chunk
     * ({@link CaptureBands}); no close-zoom blocks are kept.
     */
    static Scanned scanForCapture(ClientLevel level, LevelChunk chunk, String world) {
        int[] range = CaptureBands.range(level.getMinY(), level.getMaxY());
        Scanned out = scanLayers(level, chunk, world, range[0], range[1], true);
        out.layers.add(0, MapLayers.SURFACE);
        out.argb.add(0, ChunkScanner.scanColumns(level, chunk, world));
        out.blocks.add(0, null);
        return out;
    }

    /**
     * Cave + bands {@code lo..hi} of one chunk. {@code capture}: bands only where the slice's ceiling lies inside the
     * ground ({@link CaptureBands#counts}), a band is stored only for chunks with a real floor (walls alone are not
     * worth a tile) and no block sprites are kept.
     */
    private static Scanned scanLayers(
            ClientLevel level, LevelChunk chunk, String world, int lo, int hi, boolean capture) {
        int minY = level.getMinY();
        int bands = Math.max(0, hi - lo + 1);
        int layerCount = 1 + bands;
        int[][] floors = new int[layerCount][256]; // [0] cave, [1 + i] band lo + i; NONE / WALL / floor height
        int[] caveDepth = new int[256];
        boolean ores = OreTracker.recording();
        ChunkColumn col = new ChunkColumn(level, chunk, ores);
        ColumnAnalysis.Result r = new ColumnAnalysis.Result(bands);
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                col.at(lx, lz);
                ColumnAnalysis.analyse(col, minY, col.topY, lo, true, r);
                int i = lz * 16 + lx;
                floors[0][i] = r.caveFloor;
                caveDepth[i] = r.caveDepth;
                for (int b = 0; b < bands; b++)
                    floors[1 + b][i] =
                            capture && !CaptureBands.counts(lo + b, col.topY) ? ColumnAnalysis.NONE : r.bandFloor[b];
            }
        }
        if (ores) {
            long oreT = MapPerf.start();
            OreTracker.record(
                    world, chunk.getPos().x(), chunk.getPos().z(), OreScanner.scan(level, chunk, minY, col.oreSection));
            MapPerf.end(MapPerf.Sub.ORE, oreT);
            OreScanner.wakeNeighbours(chunk.getPos().x(), chunk.getPos().z());
        }
        Scanned out = new Scanned();
        out.lo = lo;
        out.hi = hi;
        out.ores = ores;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int li = 0; li < layerCount; li++) {
            boolean cave = li == 0;
            int band = cave ? 0 : lo + li - 1;
            int ceil = cave ? 0 : MapLayers.bandMaxY(band);
            boolean keepBlocks = !capture && (cave || Math.abs(band - playerBand) <= SPRITE_RADIUS);
            int[] fl = floors[li];
            int[] argb = new int[256];
            ChunkBlocks blocks = keepBlocks ? new ChunkBlocks() : null;
            boolean any = false;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int i = lz * 16 + lx, y = fl[i];
                    if (y == ColumnAnalysis.NONE) continue;
                    if (!capture || y != ColumnAnalysis.WALL) any = true;
                    if (y == ColumnAnalysis.WALL) {
                        boolean edge = (lx > 0 && fl[i - 1] != ColumnAnalysis.WALL)
                                || (lx < 15 && fl[i + 1] != ColumnAnalysis.WALL)
                                || (lz > 0 && fl[i - 16] != ColumnAnalysis.WALL)
                                || (lz < 15 && fl[i + 16] != ColumnAnalysis.WALL);
                        argb[i] = MapPalette.wall(edge);
                        continue;
                    }
                    int wx = chunk.getPos().getMinBlockX() + lx,
                            wz = chunk.getPos().getMinBlockZ() + lz;
                    BlockState st = chunk.getBlockState(pos.set(wx, y, wz));
                    int depth = Math.max(0, cave ? caveDepth[i] : ceil - y);
                    double depthF = MapPalette.caveFactor(depth);
                    if (st.getFluidState().is(FluidTags.WATER)) {
                        argb[i] = MapPalette.shade(waterOverBed(level, chunk, wx, wz, y, minY, pos), depthF);
                        if (blocks != null) blocks.setOther(i, y);
                        continue;
                    }
                    BlockTextures.Top top = BlockTextures.top(st);
                    int tintMul = BlockTextures.tintMultiplier(top, st, level, pos.set(wx, y, wz));
                    int rgb = BlockTextures.colorFor(top, tintMul, st.getMapColor(chunk, pos).col);
                    int dN = lz > 0 && isFloor(fl[i - 16]) ? y - fl[i - 16] : 0;
                    int dW = lx > 0 && isFloor(fl[i - 1]) ? y - fl[i - 1] : 0;
                    argb[i] = MapPalette.cave(rgb, dN, dW, depth);
                    if (blocks != null) {
                        if (top.sprite() != null)
                            blocks.setLand(i, st, y, tintMul, MapPalette.lightFactor(dN, dW) * depthF);
                        else blocks.setOther(i, y);
                    }
                }
            }
            out.layers.add(cave ? MapLayers.CAVE : MapLayers.bandLayer(band));
            out.argb.add(any ? argb : null); // null = nothing anywhere in this chunk for the layer
            out.blocks.add(any ? blocks : null);
        }
        return out;
    }

    private static boolean isFloor(int v) {
        return v != ColumnAnalysis.NONE && v != ColumnAnalysis.WALL;
    }

    /** Water whose top block is at {@code y}: the bed blended with the water colour by depth, like the surface layer. */
    private static int waterOverBed(
            ClientLevel level, LevelChunk chunk, int wx, int wz, int y, int minY, BlockPos.MutableBlockPos pos) {
        int depth = 1, yy = y;
        while (depth < MapPalette.WATER_DEPTH_FULL + 2
                && yy - 1 >= minY
                && chunk.getBlockState(pos.set(wx, yy - 1, wz)).getFluidState().is(FluidTags.WATER)) {
            depth++;
            yy--;
        }
        int bedY = yy - 1;
        int bed = 0x101820;
        if (bedY >= minY) {
            BlockState bs = chunk.getBlockState(pos.set(wx, bedY, wz));
            if (!bs.getFluidState().is(FluidTags.WATER))
                bed = BlockTextures.color(bs, level, pos, bs.getMapColor(chunk, pos).col);
        }
        return MapPalette.waterOverBed(bed, BlockTextures.waterColor(level, pos.set(wx, y, wz)), depth);
    }

    /**
     * Writes a scan into the tiles of every store. False (nothing written) while a needed tile is still loading from
     * disk. {@code cache}: also keep / drop the close-zoom blocks in {@link ChunkBlockCache} (live only).
     */
    static boolean write(List<TileStore> stores, String world, int cx, int cz, Scanned s, boolean cache) {
        int tx = TileCoords.tileOfChunk(cx), tz = TileCoords.tileOfChunk(cz);
        MapTile[][] tiles = new MapTile[s.layers.size()][stores.size()];
        for (int i = 0; i < s.layers.size(); i++) {
            TileKey key = new TileKey(world, s.layers.get(i), tx, tz);
            for (int k = 0; k < stores.size(); k++) {
                TileStore store = stores.get(k);
                if (s.argb.get(i) == null && !store.exists(key)) continue; // nothing here and no tile to clear
                MapTile t = store.get(key);
                if (!t.isReady()) return false;
                tiles[i][k] = t;
            }
        }
        int ox = TileCoords.chunkLocal(cx), oz = TileCoords.chunkLocal(cz);
        for (int i = 0; i < s.layers.size(); i++) {
            int[] argb = s.argb.get(i);
            for (MapTile t : tiles[i]) {
                if (t == null) continue;
                for (int lz = 0; lz < 16; lz++)
                    for (int lx = 0; lx < 16; lx++) t.set(ox + lx, oz + lz, argb == null ? 0 : argb[lz * 16 + lx]);
            }
            if (!cache) continue;
            ChunkBlocks b = s.blocks.get(i);
            if (b != null) ChunkBlockCache.put(world, s.layers.get(i), cx, cz, b);
            else ChunkBlockCache.remove(world, s.layers.get(i), cx, cz);
        }
        return true;
    }

    /** The layers of a scan that have pixels (what a capture records as written). */
    static List<String> writtenLayers(Scanned s) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < s.layers.size(); i++) if (s.argb.get(i) != null) out.add(s.layers.get(i));
        return out;
    }

    private CaveScanner() {}
}
