package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.feature.map.obs.ObsIo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Future;

/**
 * The {@link ScanDone} of each map world, kept for the session and saved as {@code <live root>/<world>/scanned.bin} next to
 * the live tiles (and as {@code scanned.bin} in a capture's own folder). Loaded on first use; changed sets are saved every
 * {@value #SAVE_MS} ms on a background thread, and on disconnect / exit. Main thread, except the writes.
 */
public final class ScanStore {

    private static final long SAVE_MS = 30_000L;
    private static final Map<String, ScanDone> SETS = new HashMap<>();
    private static long lastSave;

    private static Path file(String world) {
        TileStore live = MapModule.live();
        return live == null ? null : live.root().resolve(world).resolve("scanned.bin");
    }

    /** The world's done-set (loaded from disk on first use, empty when there is none). */
    public static synchronized ScanDone get(String world) {
        return SETS.computeIfAbsent(world, w -> {
            Path f = file(w);
            return f == null ? new ScanDone() : load(f);
        });
    }

    /** A finished capture's chunks join the world's: they are done for the live scan too. */
    public static void mergeCapture(String world, ScanDone captured) {
        get(world).merge(captured);
    }

    /** "Rescan here": forgets the chunks within {@code radius} of (cx, cz) in the world's set and in running captures; returns how many were done. */
    public static int rescanHere(String world, int cx, int cz, int radius) {
        int n = get(world).clearArea(cx, cz, radius);
        for (CaptureSession s : Captures.sessions())
            if (s.world().equals(world)) n += s.done().clearArea(cx, cz, radius);
        return n;
    }

    public static void tick(long nowMs) {
        if (nowMs - lastSave < SAVE_MS) return;
        lastSave = nowMs;
        saveAll(false);
    }

    /** Saves every changed set; {@code wait} blocks until written (exit). */
    public static synchronized void saveAll(boolean wait) {
        for (Map.Entry<String, ScanDone> e : SETS.entrySet()) {
            ScanDone d = e.getValue();
            Path f = file(e.getKey());
            if (!d.dirty() || f == null) continue;
            var task = saveAsync(f, d);
            if (wait) ObsIo.await(task);
        }
    }

    /**
     * Takes a copy now and writes it on the file's {@link ObsIo} thread. The set counts as saved from the copy on, so an edit made
     * while the write runs stays dirty; a write that fails marks it dirty again, so the next save retries.
     */
    static Future<?> saveAsync(Path f, ScanDone d) {
        ScanDone copy = d.copy();
        d.markClean();
        return ObsIo.submit(f.toFile(), () -> {
            if (!save(f, copy)) d.markDirty();
        });
    }

    public static synchronized void clear() {
        SETS.clear();
    }

    /** Writes the set; false when it could not be written (it is saved again at the next change). */
    public static boolean save(Path f, ScanDone d) {
        try {
            AtomicFiles.write(f, d.toBytes());
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** The saved set; empty when there is none, and when the file is not a scan file (it is then kept as {@code .bad-<epoch>}). */
    public static ScanDone load(Path f) {
        if (!Files.isRegularFile(f)) return new ScanDone();
        try {
            ScanDone d = ScanDone.parse(Files.readAllBytes(f));
            if (d != null) return d;
            AtomicFiles.quarantine(f.toFile(), new IOException("not a scan file"));
        } catch (IOException e) {
            AtomicFiles.quarantine(f.toFile(), e);
        }
        return new ScanDone();
    }

    private ScanStore() {}
}
