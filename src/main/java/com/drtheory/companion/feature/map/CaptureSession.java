package com.drtheory.companion.feature.map;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * One clean capture of one world: its folder ({@code map/captures/<world>/<stamp>/}), the {@link TileStore} on its
 * {@code tiles/} directory and the numbers the status line shows (running time without pauses, distinct chunks scanned,
 * tiles written, layers, bounds, chunks that unloaded before they were scanned, disk size). States: ACTIVE (scanning),
 * PAUSED (keeps its folder and counters, scans nothing) and FINISHED. State and counters are for the main thread; the
 * disk size is measured on the IO thread ({@link #measureDisk}).
 */
public final class CaptureSession {

    public enum State {
        ACTIVE,
        PAUSED,
        FINISHED
    }

    private final String world, name;
    private final Path dir;
    private final TileStore store;
    private final long startedMs;
    private State state = State.ACTIVE;
    private long runSince, activeMs, endedMs;
    private boolean requeue = true;
    private final Set<Long> chunks = new HashSet<>();
    private final Set<TileKey> tiles = new HashSet<>();
    private final TreeSet<String> layers = new TreeSet<>();
    private int minCx = Integer.MAX_VALUE,
            minCz = Integer.MAX_VALUE,
            maxCx = Integer.MIN_VALUE,
            maxCz = Integer.MIN_VALUE;
    private int missed;
    private volatile long diskBytes;
    private long diskCheckedMs;

    /** The chunks this capture has scanned completely (its own set, empty at the start): each is scanned once per session. */
    private final ScanDone done = new ScanDone();

    public ScanDone done() {
        return done;
    }

    public CaptureSession(String world, String name, Path dir, TileStore store, long nowMs) {
        this.world = world;
        this.name = name;
        this.dir = dir;
        this.store = store;
        this.startedMs = nowMs;
        this.runSince = nowMs;
    }

    public String world() {
        return world;
    }

    public String name() {
        return name;
    }

    public Path dir() {
        return dir;
    }

    public TileStore store() {
        return store;
    }

    public State state() {
        return state;
    }

    public boolean running() {
        return state != State.FINISHED;
    }

    public boolean active() {
        return state == State.ACTIVE;
    }

    public int chunks() {
        return chunks.size();
    }

    public int tiles() {
        return tiles.size();
    }

    public int missed() {
        return missedChunks.size() + missed;
    }

    public long diskBytes() {
        return diskBytes;
    }

    public List<String> layers() {
        return List.copyOf(layers);
    }

    public void pause(long nowMs) {
        if (state != State.ACTIVE) return;
        activeMs += nowMs - runSince;
        state = State.PAUSED;
    }

    public void resume(long nowMs) {
        if (state != State.PAUSED) return;
        runSince = nowMs;
        requeue = true; // chunks loaded while paused were not queued
        state = State.ACTIVE;
    }

    public void finish(long nowMs) {
        if (state == State.FINISHED) return;
        if (state == State.ACTIVE) activeMs += nowMs - runSince;
        endedMs = nowMs;
        state = State.FINISHED;
    }

    /** True once after start / resume: the loaded chunks around the player are to be queued. */
    public boolean consumeRequeue() {
        boolean r = requeue;
        requeue = false;
        return r;
    }

    /** Running time (pauses not counted). */
    public long elapsedMs(long nowMs) {
        return state == State.ACTIVE ? activeMs + (nowMs - runSince) : activeMs;
    }

    /** A chunk was scanned into the capture, writing these layers. */
    public void record(int cx, int cz, Collection<String> written) {
        chunks.add(TileCoords.packChunk(cx, cz));
        missedChunks.remove(TileCoords.packChunk(cx, cz));
        minCx = Math.min(minCx, cx);
        minCz = Math.min(minCz, cz);
        maxCx = Math.max(maxCx, cx);
        maxCz = Math.max(maxCz, cz);
        for (String l : written) {
            layers.add(l);
            tiles.add(new TileKey(world, l, TileCoords.tileOfChunk(cx), TileCoords.tileOfChunk(cz)));
        }
    }

    /** A queued chunk unloaded before it was scanned. */
    /** A queued chunk unloaded before it was scanned: counted once however often it happens, and forgotten when the chunk is scanned after all. */
    public void recordMissed(long chunk) {
        missedChunks.add(chunk);
    }

    private final Set<Long> missedChunks = new HashSet<>();

    public void recordMissed() {
        missed++;
    }

    /** Block box of the chunks scanned, or null when none. */
    public CaptureMeta.Bounds bounds() {
        return chunks.isEmpty()
                ? null
                : new CaptureMeta.Bounds(minCx * 16, minCz * 16, maxCx * 16 + 15, maxCz * 16 + 15);
    }

    public CaptureMeta meta(String modVersion) {
        return new CaptureMeta(
                CaptureMeta.FORMAT,
                world,
                Instant.ofEpochMilli(startedMs).toString(),
                endedMs == 0 ? "" : Instant.ofEpochMilli(endedMs).toString(),
                activeMs,
                chunks(),
                tiles(),
                layers(),
                bounds(),
                missed,
                modVersion);
    }

    /** Whether the disk size should be measured again (every 5 s while running). */
    public boolean diskDue(long nowMs) {
        if (nowMs - diskCheckedMs < 5000L) return false;
        diskCheckedMs = nowMs;
        return true;
    }

    /** Sums the file sizes under the capture folder; IO thread. */
    public void measureDisk() {
        long[] sum = {0};
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    sum[0] += a.size();
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException | RuntimeException ignored) {
            // the size of what could be read is shown
        }
        diskBytes = sum[0];
    }
}
