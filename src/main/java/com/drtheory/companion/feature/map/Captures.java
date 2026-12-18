package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.FolderVersions;
import com.drtheory.companion.feature.map.obs.Observations;
import com.drtheory.companion.feature.map.obs.OreTracker;
import com.drtheory.companion.feature.map.obs.RouteStore;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.session.Session;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Clean captures of the map (plan P4): {@code drt-companion/map/captures/<world>/<yyyy-MM-dd_HH-mm-ss>/}. At most one
 * running capture (active or paused) per world, both worlds may have one; older captures stay on disk. While one is
 * active {@link CaptureScanner} scans every loaded chunk of that world into it (and into live). Finish writes
 * {@code capture.json} and copies the world's {@code map/observations/<world>/} next to the tiles, off the main thread.
 * <p>
 * Display: the map shows the running capture of the viewed world, else the newest one on disk, as its top source
 * ({@link MapSource}). Main thread, except the IO task of {@link #finish}. A capture still running at game exit is
 * finished by {@link #close()}.
 */
public final class Captures {

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion map");
    /** CPU tiles a capture keeps (1 MB each): it touches the surface, the cave and many bands per 512-block region. */
    public static final int MAX_CAPTURE_TILES = 128;

    private static final long RECHECK_MS = 3000L;

    private static Path root, observations;
    private static ExecutorService io;
    private static final Map<String, CaptureSession> RUNNING = new HashMap<>();
    /** Per world: the newest capture on disk (or the running one) as a tile store, rechecked every few seconds. */
    private static final Map<String, Shown> SHOWN = new HashMap<>();

    private static TileStore lastShownStore;
    private static TileTextures textures;
    private static MapPackExporter.Progress export;

    private static final class Shown {
        String name;
        TileStore store;
        long checkedMs;
    }

    /** @param captures {@code drt-companion/map/captures}; @param obs {@code drt-companion/map/observations} */
    public static void init(Path captures, Path obs, ExecutorService ioThread, TileTextures captureTextures) {
        root = captures;
        observations = obs;
        io = ioThread;
        textures = captureTextures;
    }

    public static Path root() {
        return root;
    }

    // ------------------------------------------------------------------ lifecycle

    /** Ends a capture: saves its tiles, then (IO thread) copies the world's observations and writes capture.json. */
    public static void finish(String world, long nowMs) {
        CaptureSession s = RUNNING.remove(world);
        if (s == null) return;
        s.finish(nowMs);
        ScanStore.mergeCapture(
                world, s.done()); // the chunks this capture scanned completely are done for the live scan too
        OreTracker.save(world); // so the copy below holds the latest ores.json
        CaptureScanner.clear();
        s.store().saveAll(); // queued on the IO thread before the task below, which therefore sees every tile
        Shown sh = new Shown();
        sh.name = s.name();
        sh.store = s.store();
        sh.checkedMs = nowMs;
        SHOWN.put(world, sh);
        Observations.saveAll(world); // the copy below must see the latest spawns, elites, ponds and region samples
        final CaptureMeta meta = s.meta(ModVersion.VERSION);
        final Path obs = observations == null ? null : observations.resolve(world);
        io.execute(() -> {
            try {
                ScanStore.save(s.dir().resolve("scanned.bin"), s.done());
                if (obs != null && Files.isDirectory(obs)) copyTree(obs, s.dir().resolve(CaptureIndex.OBSERVATIONS));
                AtomicFiles.write(s.dir().resolve(CaptureIndex.META).toFile(), meta.toJson());
            } catch (IOException | RuntimeException e) {
                LOG.warn("Capture {} could not be finished cleanly: {}", s.dir(), e.toString());
            }
            s.measureDisk();
        });
    }

    /**
     * Whether a file of the observations is left out of a capture: backups ({@code .bak}, {@code .v<N>.bak}), quarantined files
     * ({@code .bad-<epoch>}), the temp files of an interrupted write, the folder's {@code migrations.json}, none of which is data, and the
     * player's {@code routes.json}, which stays private.
     */
    static boolean isLocalOnly(Path p) {
        String n = p.getFileName().toString();
        return n.endsWith(".bak")
                || n.contains(".bad-")
                || n.matches(".+\\.atomic-\\d+\\.tmp")
                || n.equals(FolderVersions.FILE)
                || n.equals(RouteStore.FILE); // the player's own routes are not part of a capture or a pack
    }

    /** Copies a directory tree (observations are a few small files); what {@link #isLocalOnly} names is left out. */
    static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else if (!isLocalOnly(p)) {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    // ------------------------------------------------------------------ queries

    /** The running (active or paused) capture of a world, or null. */
    public static CaptureSession running(String world) {
        return world == null ? null : RUNNING.get(world);
    }

    /** The active (scanning) capture of a world, or null. */
    public static CaptureSession active(String world) {
        CaptureSession s = running(world);
        return s != null && s.active() ? s : null;
    }

    public static boolean anyRunning() {
        return !RUNNING.isEmpty();
    }

    public static boolean anyActive() {
        for (CaptureSession s : RUNNING.values()) if (s.active()) return true;
        return false;
    }

    public static List<CaptureSession> sessions() {
        return new ArrayList<>(RUNNING.values());
    }

    /** The capture the map shows for a world (running, else newest on disk), as a tile store; null when there is none. */
    public static TileStore displayStore(String world) {
        if (root == null || world == null) return null;
        CaptureSession r = RUNNING.get(world);
        TileStore found;
        if (r != null) {
            found = r.store();
        } else {
            long now = System.currentTimeMillis();
            Shown sh = SHOWN.computeIfAbsent(world, w -> new Shown());
            if (now - sh.checkedMs >= RECHECK_MS) {
                sh.checkedMs = now;
                CaptureIndex.Info newest = CaptureIndex.newest(root, world);
                String name = newest == null ? null : newest.name();
                if (!Objects.equals(name, sh.name) || sh.store == null && name != null) {
                    sh.name = name;
                    sh.store = newest == null ? null : new TileStore(newest.tilesDir(), io, MAX_CAPTURE_TILES);
                }
            }
            found = sh.store;
        }
        if (found != lastShownStore) { // other tiles behind the same keys: the GPU copies are stale
            lastShownStore = found;
            if (textures != null) textures.clear();
        }
        return found;
    }

    // ------------------------------------------------------------------ export

    /** The running export (null when none was started); finished ones stay until the next start. */
    public static MapPackExporter.Progress export() {
        return export != null && !export.finished ? export : null;
    }

    private static MapPackExporter.Progress exportToReport;

    /** The export folder: {@code drt-companion/map/export}. */
    public static Path exportDir() {
        return root.resolveSibling("export");
    }

    /**
     * Starts an export of the live tiles (flushed to disk first, on the export thread) and the observation files of the worlds, with the
     * current pack filling every tile the live map lacks. No capture is needed. Returns the progress, or null when one is running or there
     * is nothing to export.
     */
    public static MapPackExporter.Progress startExport(List<String> requested) {
        return startExport(requested, "");
    }

    /** As above; {@code packVersion} (a {@link PackMeta#cleanVersion} text, or empty) is written into the pack's {@code pack.json}. */
    public static MapPackExporter.Progress startExport(List<String> requested, String packVersion) {
        List<String> worlds = requested.stream().filter(MapWorld::isExportable).toList(); // never a guild village
        TileStore live = MapModule.live();
        if (root == null || live == null || export() != null) return null;
        for (String w : worlds) { // the export reads the observation files: make them current first
            OreTracker.save(w);
            Observations.saveAll(w);
        }
        live.saveAll();
        PackStore pack = MapModule.pack();
        List<MapPackExporter.Choice> choices =
                MapPackExporter.choose(worlds, live.root(), pack == null ? Set.of() : packWorlds(pack), observations);
        if (choices.isEmpty()) return null;
        export = MapPackExporter.start(
                choices,
                pack,
                exportDir(),
                LocalDate.now(),
                ModVersion.VERSION,
                observations,
                live::drain,
                packVersion);
        exportToReport = export;
        return export;
    }

    /** The worlds the pack has: those with tiles and those with observation files only (a dungeon whose points came in a pack): all re-export. */
    private static Set<String> packWorlds(PackStore pack) {
        Set<String> w = new HashSet<>(pack.worlds());
        w.addAll(pack.observationWorlds());
        return w;
    }

    private static void reportExport() {
        MapPackExporter.Progress p = exportToReport;
        if (p == null || !p.finished) return;
        exportToReport = null;
        if (p.error != null) {
            Session.chat("§cMap pack export failed: §f" + p.error);
        } else {
            Session.chat(
                    "§aMap pack written (" + p.done + " tiles): §f" + p.result + "§7. Copy it to §f"
                            + MapModule.packPath()
                            + "§7 (a running game loads it within seconds; replacing an older one needs the game closed on Windows) and attach it to the release.");
        }
    }

    // ------------------------------------------------------------------ per tick / exit

    public static void tick(long nowMs) {
        reportExport();
        for (CaptureSession s : RUNNING.values()) {
            s.store().tick(nowMs);
            if (s.diskDue(nowMs)) io.execute(s::measureDisk);
        }
        for (Shown sh : SHOWN.values()) if (sh.store != null) sh.store.tick(nowMs);
    }

    /** Game exit: finishes running captures and waits for the IO thread. */
    public static void close() {
        if (io == null) return;
        long now = System.currentTimeMillis();
        for (String w : new ArrayList<>(RUNNING.keySet())) finish(w, now);
        io.shutdown();
        try {
            if (!io.awaitTermination(15, TimeUnit.SECONDS)) LOG.warn("Captures: IO thread still busy at exit");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Disconnect: queued chunks belong to the old level. */
    public static void onDisconnect() {
        CaptureScanner.clear();
        for (CaptureSession s : RUNNING.values()) s.store().saveAll();
    }

    private Captures() {}
}
