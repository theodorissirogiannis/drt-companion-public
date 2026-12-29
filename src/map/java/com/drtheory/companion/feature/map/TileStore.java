package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.LogTag;
import com.drtheory.companion.core.text.Parse;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The CPU side of the map: tiles of one root directory ({@code <root>/<world>/<layer>/r.<rx>.<rz>.png}), loaded lazily and
 * kept in a bounded LRU. P1 has one root (the live map under {@code drt-companion/map/live}); P4 adds capture / shipped
 * roots by creating more stores.
 * <p>
 * Threads: all methods are for the main thread. Disk IO runs on the single {@code io} thread (loads and saves in one FIFO
 * queue, so a tile evicted and asked for again reads the file only after its save finished). A tile that is still loading
 * is returned with {@link MapTile#isReady()} false; nobody touches its pixels until it is ready. Saving takes a pixel copy
 * on the main thread (about 1 MB) and encodes + writes it off-thread (temp file, then rename). Nothing here blocks on IO
 * except {@link #close()} (game exit) and {@link #drain()}.
 */
public final class TileStore implements TileSource {

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion map");
    /** Periodic save: how often, and how many tiles per call (spreads the 1 MB copies over ticks). */
    public static final long SAVE_PERIOD_MS = 30_000L;

    private static final int SAVES_PER_CALL = 2;

    private final Path root;
    private final ExecutorService io;
    private final LruCache<TileKey, MapTile> cache;
    private long lastSaveMs;
    private boolean periodicPending;

    /** @param maxTiles memory bound: maxTiles x 1 MB of CPU pixels (loading and unsaved tiles may briefly exceed it). */
    public TileStore(Path root, ExecutorService io, int maxTiles) {
        this.root = root;
        this.io = io;
        this.cache = new LruCache<>(maxTiles, this::evicted, (k, t) -> t.isReady());
    }

    public Path root() {
        return root;
    }

    /** The tile for a key: cached, or a new one that loads from disk in the background (check {@link MapTile#isReady()}). */
    @Override
    public MapTile get(TileKey key) {
        MapTile t = cache.get(key);
        if (t != null) return t;
        t = new MapTile();
        final MapTile loading = t;
        cache.put(key, t); // may evict others; a loading tile is never evicted
        io.execute(() -> load(key, loading));
        return t;
    }

    /** The cached tile for a key without loading it, or null (the map screen asks this for tiles that may not exist). */
    @Override
    public MapTile peek(TileKey key) {
        return cache.get(key);
    }

    /** Whether a tile exists: in memory, or as a file on disk (one stat call). */
    public boolean exists(TileKey key) {
        return cache.get(key) != null || Files.isRegularFile(key.file(root));
    }

    /**
     * Layers of a world (sorted): the folders on disk plus the layers of tiles in memory (a layer's folder only appears
     * with its first save). Small directory listing, main thread.
     */
    public List<String> layers(String world) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<TileKey, MapTile> e : cache.entries()) {
            TileKey k = e.getKey();
            if (k.world().equals(world) && !out.contains(k.layer())) out.add(k.layer());
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root.resolve(world))) {
            for (Path p : ds)
                if (Files.isDirectory(p) && !out.contains(p.getFileName().toString()))
                    out.add(p.getFileName().toString());
        } catch (IOException | RuntimeException ignored) {
            // no folder yet: nothing on disk
        }
        Collections.sort(out);
        return out;
    }

    /** Tiles of a world / layer that have a file on disk, as {@code (rx << 32) | (rz & 0xFFFFFFFF)}. */
    public Set<Long> tilesOnDisk(String world, String layer) {
        Set<Long> out = new HashSet<>();
        try (DirectoryStream<Path> ds =
                Files.newDirectoryStream(root.resolve(world).resolve(layer), "r.*.*.png")) {
            for (Path p : ds) {
                String[] parts = p.getFileName().toString().split("\\.");
                if (parts.length != 4) continue;
                OptionalInt rx = Parse.intOf(parts[1]), rz = Parse.intOf(parts[2]);
                if (rx.isPresent() && rz.isPresent()) out.add(TileCoords.packChunk(rx.getAsInt(), rz.getAsInt()));
            }
        } catch (IOException | RuntimeException ignored) {
            // no folder yet: nothing on disk
        }
        return out;
    }

    public int cachedCount() {
        return cache.size();
    }

    private void load(TileKey key, MapTile t) {
        Path f = key.file(root);
        try {
            if (Files.isRegularFile(f)) {
                try {
                    fill(Files.readAllBytes(f), t);
                } catch (IOException e) {
                    AtomicFiles.quarantine(f.toFile(), e); // kept as <tile>.bad-<epoch>, the tile starts empty
                    Arrays.fill(t.rawPixels(), 0);
                }
            }
        } catch (Throwable e) {
            LOG.warn(LogTag.MAP + "Map tile load failed: {}", f, e);
        } finally {
            t.markReady();
        }
    }

    /** Decodes a tile PNG into the tile's pixels (IO thread, tile not ready yet); wrong size or broken PNG = IOException. */
    public static void fill(byte[] png, MapTile t) throws IOException {
        PngCodec.Image img = PngCodec.decode(png);
        if (img.width() != MapTile.SIZE || img.height() != MapTile.SIZE)
            throw new IOException("size " + img.width() + "x" + img.height());
        System.arraycopy(img.argb(), 0, t.rawPixels(), 0, t.rawPixels().length);
    }

    private void evicted(TileKey key, MapTile t) {
        if (t.isReady() && t.isDirty()) save(key, t);
    }

    /** Takes a pixel copy and writes it on the IO thread. */
    private void save(TileKey key, MapTile t) {
        int[] px = t.snapshotAndClean();
        io.execute(() -> write(key, t, px));
    }

    private void write(TileKey key, MapTile t, int[] px) {
        Path f = key.file(root);
        try {
            Files.createDirectories(f.getParent());
            long encT = Perf.start();
            byte[] png = PngCodec.encode(px, MapTile.SIZE, MapTile.SIZE);
            Perf.end(MapPerfKeys.PNG_ENCODE, encT);
            AtomicFiles.write(f, png);
        } catch (Throwable e) {
            LOG.warn(LogTag.MAP + "Map tile save failed: {}", f, e);
            t.markDirty(); // tries again at the next save if the tile is still cached
        }
    }

    /** Main-thread tick: starts a periodic save every {@link #SAVE_PERIOD_MS}, a few tiles per call. */
    public void tick(long nowMs) {
        cache.retrim();
        if (!periodicPending && nowMs - lastSaveMs >= SAVE_PERIOD_MS) periodicPending = true;
        if (!periodicPending) return;
        int n = 0;
        boolean more = false;
        for (Map.Entry<TileKey, MapTile> e : cache.entries()) {
            MapTile t = e.getValue();
            if (!t.isReady() || !t.isDirty()) continue;
            if (n >= SAVES_PER_CALL) {
                more = true;
                break;
            }
            save(e.getKey(), t);
            n++;
        }
        if (!more) {
            periodicPending = false;
            lastSaveMs = nowMs;
        }
    }

    /** Queues a save of every dirty tile now (disconnect); returns at once. */
    public void saveAll() {
        List<Map.Entry<TileKey, MapTile>> all = cache.entries();
        for (Map.Entry<TileKey, MapTile> e : all)
            if (e.getValue().isReady() && e.getValue().isDirty()) save(e.getKey(), e.getValue());
    }

    /** Blocks until the IO queue is empty (tests, exit). */
    public void drain() {
        try {
            io.submit(() -> {}).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            LOG.warn(LogTag.MAP + "Map IO drain interrupted", e);
        }
    }

    /** Game exit: saves everything and waits for the IO thread (up to 15 s). */
    public void close() {
        saveAll();
        io.shutdown();
        try {
            if (!io.awaitTermination(15, TimeUnit.SECONDS))
                LOG.warn(LogTag.MAP + "Map tiles: IO thread still busy at exit");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
