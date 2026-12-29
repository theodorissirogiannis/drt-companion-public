package com.drtheory.companion.feature.maptools.export;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.feature.map.ObservationBounds;
import com.drtheory.companion.feature.map.TileCoords;
import com.drtheory.companion.feature.map.TileKey;
import com.drtheory.companion.feature.map.packs.PackMeta;
import com.drtheory.companion.feature.map.packs.PackNames;
import com.drtheory.companion.feature.map.packs.PackStore;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a map pack ({@code drt-map-pack-<date>.zip}, layout and {@code pack.json} as in {@link PackStore}) from the live map tiles
 * ({@code drt-companion/map/live}, what the live scan wrote while playing), plus the current pack's tiles for every tile the live map does
 * not have (a world with no live tiles takes the pack's alone); no capture is needed. The observation files (chests, ponds, ores, spawns,
 * regions) of every chosen world are included, newest source first (the live observation folder, else the current pack's). The zip is
 * written under {@code drt-companion/map/export/} (to a {@code .tmp} first, then renamed); the owner copies it to
 * {@code config/drt-map-pack.zip} and to the release.
 * <p>
 * {@link #choose} is the pure planning step; {@link #run} does the IO and is meant for a background thread: it only
 * touches {@link Progress}' volatile fields from there. The PNG bytes are copied unchanged.
 */
public final class MapPackExporter {

    /** Where one world's tiles come from: the live tile folder ({@code live} is its root, {@code <live>/<world>/<layer>/r.x.z.png}), or null for the current pack alone. */
    public record Choice(String world, Path live) {
        public boolean fromLive() {
            return live != null;
        }
    }

    /** What the export thread reports; read from the main thread. */
    public static final class Progress {
        public volatile int done, total;
        public volatile boolean finished;
        public volatile Path result;
        public volatile String error;
    }

    private static final Pattern TILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.png");

    /**
     * Picks the source of each world: the live tiles when the live folder holds tiles of it, else the pack when it has the world; a
     * world with neither is left out.
     *
     * @param liveRoot   the live tile folder ({@code map/live})
     * @param packWorlds worlds of the current pack
     */
    public static List<Choice> choose(List<String> worlds, Path liveRoot, Set<String> packWorlds) {
        return choose(worlds, liveRoot, packWorlds, null);
    }

    /**
     * As above; a world with no tiles anywhere but a {@code pois.json} in {@code obsRoot/<world>} (a dungeon whose points were placed
     * before its tiles were scanned, or came from a pack) is still chosen, without tiles, so its points are exported.
     */
    public static List<Choice> choose(List<String> worlds, Path liveRoot, Set<String> packWorlds, Path obsRoot) {
        List<Choice> out = new ArrayList<>();
        for (String w : worlds) {
            if (!MapWorld.isExportable(w)) continue; // guild villages are never exported
            if (liveRoot != null && hasTiles(liveRoot.resolve(w))) out.add(new Choice(w, liveRoot));
            else if (packWorlds.contains(w)) out.add(new Choice(w, null));
            else if (obsRoot != null && hasObservations(obsRoot.resolve(w))) out.add(new Choice(w, null));
        }
        return out;
    }

    /** A dungeon without tiles may still carry placed points of interest or observed spawns / elites. */
    static boolean hasObservations(Path dir) {
        for (String f : new String[] {"pois.json", "spawns.json", "elites.json", "beacons.json"})
            if (Files.isRegularFile(dir.resolve(f))) return true;
        return false;
    }

    /** Whether a world's tile folder holds at least one tile ({@code <layer>/r.x.z.png}). */
    static boolean hasTiles(Path worldDir) {
        try (DirectoryStream<Path> layers = Files.newDirectoryStream(worldDir)) {
            for (Path layerDir : layers) {
                if (!Files.isDirectory(layerDir)) continue;
                try (DirectoryStream<Path> files = Files.newDirectoryStream(layerDir, "r.*.*.png")) {
                    for (Path f : files) if (parseTileName(f.getFileName().toString()) != null) return true;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    /** Output name for a day: {@code drt-map-pack-2026-11-30.zip}. */
    public static String fileName(LocalDate day) {
        return "drt-map-pack-" + DateTimeFormatter.ISO_LOCAL_DATE.format(day) + ".zip";
    }

    /** "r.-3.4.png" -> {-3, 4}, else null. */
    static int[] parseTileName(String file) {
        Matcher m = TILE.matcher(file);
        if (!m.matches()) return null;
        try {
            return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record Item(TileKey key, Path file) {}

    /**
     * Writes the zip into {@code outDir}; blocking, for a background thread. {@code pack} may be null.
     *
     * @return the zip's path
     */
    public static Path run(
            List<Choice> choices, MapPack pack, Path outDir, LocalDate day, String modVersion, Progress p)
            throws IOException {
        return run(choices, pack, outDir, day, modVersion, p, null);
    }

    /**
     * As above, and each chosen world's observation files ({@link PackStore#OBSERVATION_FILES}) go in under
     * {@code <world>/observations/}: from {@code liveObservations/<world>} (the folder the observers write; newest) when the file is
     * there, else the current pack's.
     */
    public static Path run(
            List<Choice> choices,
            MapPack pack,
            Path outDir,
            LocalDate day,
            String modVersion,
            Progress p,
            Path liveObservations)
            throws IOException {
        return run(choices, pack, outDir, day, modVersion, p, liveObservations, "");
    }

    /** As above, with the pack's own version written into {@code pack.json} ({@code packVersion}, empty for none). */
    public static Path run(
            List<Choice> choices,
            MapPack pack,
            Path outDir,
            LocalDate day,
            String modVersion,
            Progress p,
            Path liveObservations,
            String packVersion)
            throws IOException {
        List<Item> items = new ArrayList<>();
        Set<TileKey> seen = new HashSet<>();
        for (Choice c : choices) {
            if (c.fromLive()) {
                Path worldTiles = c.live().resolve(c.world());
                try (DirectoryStream<Path> layers = Files.newDirectoryStream(worldTiles)) {
                    for (Path layerDir : layers) {
                        if (!Files.isDirectory(layerDir)) continue;
                        try (DirectoryStream<Path> files = Files.newDirectoryStream(layerDir, "r.*.*.png")) {
                            for (Path f : files) {
                                int[] xz = parseTileName(f.getFileName().toString());
                                if (xz == null) continue;
                                try {
                                    TileKey key = new TileKey(
                                            c.world(), layerDir.getFileName().toString(), xz[0], xz[1]);
                                    if (seen.add(key)) items.add(new Item(key, f));
                                } catch (IllegalArgumentException ignored) {
                                    // a file name that is not a tile's: left out
                                }
                            }
                        }
                    }
                } catch (NoSuchFileException ignored) { // no live tiles of this world: the pack alone
                }
            }
            if (pack != null) { // the pack fills every tile the live map does not have
                for (String layer : pack.layers(c.world()))
                    for (long t : pack.tiles(c.world(), layer)) {
                        TileKey key = new TileKey(c.world(), layer, TileCoords.chunkX(t), TileCoords.chunkZ(t));
                        if (seen.add(key)) items.add(new Item(key, null));
                    }
            }
        }
        p.total = items.size();
        Files.createDirectories(outDir);
        String base = fileName(day);
        String name =
                ExportNames.unique(base.substring(0, base.length() - 4), n -> Files.exists(outDir.resolve(n + ".zip")))
                        + ".zip";
        Path out = outDir.resolve(name);
        Path tmp = AtomicFiles.createTemp(out);
        // pack.json numbers
        Map<String, Map<String, Integer>> counts = new TreeMap<>();
        Map<String, int[]> bounds = new TreeMap<>();
        try (OutputStream os = Files.newOutputStream(tmp);
                ZipOutputStream zip = new ZipOutputStream(os)) {
            zip.setLevel(1); // PNGs are compressed already
            for (Item it : items) {
                byte[] png = it.file() != null ? Files.readAllBytes(it.file()) : pack.readPng(it.key());
                if (png == null) {
                    p.done++;
                    continue;
                }
                zip.putNextEntry(new ZipEntry(PackNames.toStored(PackStore.entryName(it.key()))));
                zip.write(png);
                zip.closeEntry();
                counts.computeIfAbsent(it.key().world(), w -> new TreeMap<>())
                        .merge(it.key().layer(), 1, Integer::sum);
                int[] b = bounds.computeIfAbsent(it.key().world(), w ->
                        new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE});
                b[0] = Math.min(b[0], it.key().rx());
                b[1] = Math.min(b[1], it.key().rz());
                b[2] = Math.max(b[2], it.key().rx());
                b[3] = Math.max(b[3], it.key().rz());
                p.done++;
            }
            for (Choice c : choices) {
                for (String file : PackStore.OBSERVATION_FILES) {
                    byte[] data = observationBytes(c, file, pack, liveObservations);
                    if (data == null) continue;
                    zip.putNextEntry(new ZipEntry(c.world() + "/observations/" + file));
                    zip.write(ObservationBounds.filter(
                            c.world(), file,
                            data)); // a row outside its world (filed under it while the region tab lagged) stays out
                    zip.closeEntry();
                }
            }
            TreeMap<String, PackMeta.World> worlds = new TreeMap<>();
            for (Map.Entry<String, Map<String, Integer>> e : counts.entrySet()) {
                int[] b = bounds.get(e.getKey());
                worlds.put(
                        e.getKey(),
                        new PackMeta.World(
                                e.getValue().values().stream()
                                        .mapToInt(Integer::intValue)
                                        .sum(),
                                e.getValue(),
                                b[0],
                                b[1],
                                b[2],
                                b[3]));
            }
            PackMeta meta = new PackMeta(PackMeta.FORMAT, Instant.now().toString(), modVersion, worlds, packVersion);
            zip.putNextEntry(new ZipEntry("pack.json"));
            zip.write(meta.toJson().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException | RuntimeException e) {
            AtomicFiles.discard(tmp);
            throw e;
        }
        AtomicFiles.commit(tmp, out);
        return out;
    }

    private static byte[] observationBytes(Choice c, String name, MapPack pack, Path live) throws IOException {
        if (live != null) {
            Path f = live.resolve(c.world()).resolve(name);
            if (Files.isRegularFile(f)) return Files.readAllBytes(f);
        }
        return pack == null ? null : pack.observationBytes(c.world(), name);
    }

    /** Runs {@link #run} on a daemon thread; the returned progress object fills in while it works. */
    public static Progress start(List<Choice> choices, MapPack pack, Path outDir, LocalDate day, String modVersion) {
        return start(choices, pack, outDir, day, modVersion, null);
    }

    public static Progress start(
            List<Choice> choices, MapPack pack, Path outDir, LocalDate day, String modVersion, Path liveObservations) {
        return start(choices, pack, outDir, day, modVersion, liveObservations, null);
    }

    /** As above; {@code prepare} runs first on the export thread (the live tiles are flushed to disk there). */
    public static Progress start(
            List<Choice> choices,
            MapPack pack,
            Path outDir,
            LocalDate day,
            String modVersion,
            Path liveObservations,
            Runnable prepare) {
        return start(choices, pack, outDir, day, modVersion, liveObservations, prepare, "");
    }

    /** As above, with the pack's own version for {@code pack.json}. */
    public static Progress start(
            List<Choice> choices,
            MapPack pack,
            Path outDir,
            LocalDate day,
            String modVersion,
            Path liveObservations,
            Runnable prepare,
            String packVersion) {
        Progress p = new Progress();
        // The export thread gets its own immutable copy of the choices.
        List<Choice> picked = List.copyOf(choices);
        Thread t = new Thread(
                () -> {
                    try {
                        if (prepare != null) prepare.run();
                        p.result = run(picked, pack, outDir, day, modVersion, p, liveObservations, packVersion);
                    } catch (IOException | RuntimeException e) {
                        p.error = String.valueOf(e.getMessage() == null ? e.toString() : e.getMessage());
                    } finally {
                        p.finished = true;
                    }
                },
                "drt-map-export");
        t.setDaemon(true);
        t.start();
        return p;
    }

    private MapPackExporter() {}
}
