package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.LogTag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The map pack: read-only files holding tiles as {@code <world>/<layer>/r.<rx>.<rz>.png} and a {@code pack.json} ({@link PackMeta}).
 * They come from a {@link PackSource}: the zip {@code config/drt-map-pack.zip}, or the game's resources
 * ({@code assets/drtcompanion/mappack/}, see {@link #openResources}). Opened at start and again by {@link MapModule#reloadPack} when the file changes (the entry names are indexed then; the file stays
 * open while it is the current pack); tiles are decoded lazily on the IO thread into the same bounded LRU the
 * live store uses ({@link TileStore}'s PNG rules: 512 x 512 RGBA, anything else loads empty). Worlds and layers of a pack
 * need no registration: whatever the zip contains is offered. Unreadable zips are ignored with a log line
 * ({@link #open} returns null). Main thread, except the entry reads on {@code io}.
 */
public final class PackStore implements TileSource, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion map");
    private static final Pattern ENTRY =
            Pattern.compile("([a-z0-9_+-]{1,80})/([a-z0-9_+-]{1,40})/r\\.(-?\\d+)\\.(-?\\d+)\\.png");

    /**
     * The observation files a pack carries per world, under {@code <world>/observations/}: every file of {@code map/observations/<world>/}
     * that the map draws (the one list the export and the reader share; add a new observation file here).
     */
    public static final List<String> OBSERVATION_FILES = List.of(
            "chests.json",
            "ponds.json",
            "ores.json",
            "spawns.json",
            "elites.json",
            "npcs.json",
            "regions.jsonl",
            "regions-painted.json",
            "pois.json",
            "beacons.json",
            "vault_keys.json",
            "name.txt");

    private static final Pattern OBS_ENTRY = Pattern.compile("([a-z0-9_+-]{1,80})/observations/([A-Za-z0-9_.-]{1,40})");

    private final PackSource source;
    private final Map<String, Set<String>> observations = new HashMap<>();
    private final ExecutorService io;
    private final LruCache<TileKey, MapTile> cache;
    private final Map<String, Map<String, Set<Long>>> index = new HashMap<>();
    private final PackMeta meta;

    private PackStore(PackSource source, ExecutorService io, int maxTiles) {
        this.source = PackNames.canonical(source);
        this.io = io;
        this.cache = new LruCache<>(maxTiles, (k, t) -> {}, (k, t) -> t.isReady());
        PackMeta m = null;
        for (String name : this.source.names()) {
            if (name.equals("pack.json")) {
                try {
                    byte[] b = this.source.read(name);
                    if (b != null) m = PackMeta.fromJson(new String(b, StandardCharsets.UTF_8));
                } catch (IOException err) {
                    Failures.skipped("PackStore.PackStore", err);
                }
                continue;
            }
            Matcher ob = OBS_ENTRY.matcher(name);
            if (ob.matches()) {
                if (OBSERVATION_FILES.contains(ob.group(2)))
                    observations
                            .computeIfAbsent(ob.group(1), k -> new HashSet<>())
                            .add(ob.group(2));
                continue;
            }
            Matcher mt = ENTRY.matcher(name);
            if (!mt.matches()) continue;
            index.computeIfAbsent(mt.group(1), k -> new HashMap<>())
                    .computeIfAbsent(mt.group(2), k -> new HashSet<>())
                    .add(TileCoords.packChunk(Integer.parseInt(mt.group(3)), Integer.parseInt(mt.group(4))));
        }
        this.meta = m;
    }

    /** Opens a pack, or null when the file is missing or not a readable zip. */
    public static PackStore open(Path file, ExecutorService io, int maxTiles) {
        if (file == null || !Files.isRegularFile(file)) return null;
        try {
            return new PackStore(new ZipPackSource(new ZipFile(file.toFile())), io, maxTiles);
        } catch (IOException | RuntimeException e) {
            LOG.warn(LogTag.MAP + "Map pack {} unreadable: {}", file, e.toString());
            return null;
        }
    }

    /** A pack over an opened source (the map's own or a contributed one); throws when its entries cannot be listed. */
    static PackStore of(MapPackSource.Opened opened, ExecutorService io, int maxTiles) {
        return new PackStore(PackSource.adapt(opened), io, maxTiles);
    }

    /** Whether {@code source} holds at least one tile. */
    static boolean holdsTiles(PackSource source) {
        for (String name : PackNames.canonical(source).names())
            if (ENTRY.matcher(name).matches()) return true;
        return false;
    }

    /** Opens a pack over any source (tests). */
    static PackStore open(PackSource source, ExecutorService io, int maxTiles) {
        return new PackStore(source, io, maxTiles);
    }

    /** pack.json, or null when the zip has none (or a broken one). */
    public PackMeta meta() {
        return meta;
    }

    public Set<String> worlds() {
        return Collections.unmodifiableSet(index.keySet());
    }

    /** Layers of a world in the pack (sorted). */
    public List<String> layers(String world) {
        Map<String, Set<Long>> l = index.get(world);
        List<String> out = l == null ? new ArrayList<>() : new ArrayList<>(l.keySet());
        Collections.sort(out);
        return out;
    }

    /** Tiles of a world / layer, as {@code (rx << 32) | (rz & 0xFFFFFFFF)}; empty when there are none. */
    public Set<Long> tiles(String world, String layer) {
        Map<String, Set<Long>> l = index.get(world);
        Set<Long> s = l == null ? null : l.get(layer);
        return s == null ? Set.of() : Collections.unmodifiableSet(s);
    }

    /** Whether the pack has this tile (an index lookup, no IO). */
    public boolean has(TileKey key) {
        return tiles(key.world(), key.layer()).contains(TileCoords.packChunk(key.rx(), key.rz()));
    }

    /** Raw PNG bytes of a tile (export copies them unchanged); null when absent. May be called off the main thread. */
    public byte[] readPng(TileKey key) throws IOException {
        return source.read(entryName(key));
    }

    /** Worlds that have observation files in the pack (a dungeon may carry points of interest and no tiles). */
    public Set<String> observationWorlds() {
        return Collections.unmodifiableSet(observations.keySet());
    }

    /** The text of a world's observation file ({@link #OBSERVATION_FILES}) in the pack, or null when it has none. */
    public String observation(String world, String name) {
        Set<String> names = observations.get(world);
        if (names == null || !names.contains(name)) return null;
        byte[] b = observationBytes(world, name);
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    /** Raw bytes of an observation file (the export copies them), or null. */
    public byte[] observationBytes(String world, String name) {
        try {
            return source.read(world + "/observations/" + name);
        } catch (IOException | RuntimeException ex) { // (a zip closed by a reload reads as absent)
            return null;
        }
    }

    public static String entryName(TileKey key) {
        return key.world() + "/" + key.layer() + "/r." + key.rx() + "." + key.rz() + ".png";
    }

    @Override
    public MapTile get(TileKey key) {
        MapTile t = cache.get(key);
        if (t != null) return t;
        t = new MapTile();
        final MapTile loading = t;
        cache.put(key, t);
        io.execute(() -> load(key, loading));
        return t;
    }

    @Override
    public MapTile peek(TileKey key) {
        return cache.get(key);
    }

    /** Main-thread tick: lets finished loads be evicted again. */
    public void tick() {
        cache.retrim();
    }

    private void load(TileKey key, MapTile t) {
        try {
            byte[] png = readPng(key);
            if (png != null) TileStore.fill(png, t);
        } catch (IOException | RuntimeException e) {
            LOG.warn(LogTag.MAP + "Map pack tile {} unreadable ({}); shown empty", entryName(key), e.getMessage());
            Arrays.fill(t.rawPixels(), 0);
        } finally {
            t.markReady();
        }
    }

    @Override
    public void close() {
        source.close();
    }
}
