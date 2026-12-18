package com.drtheory.companion.core.io;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where the mod reports what it could not do, through the one mod logger ({@code ModInfo.LOGGER} has the same name).
 * A failing file is logged once ({@link #io}); a failing mixin or event handler is logged at most once a minute per place
 * ({@link #boundary}), so a per-frame or per-packet failure cannot fill the log. A full disk also pauses capture ({@link #paused})
 * and tells the player once, through the hook the client entry point sets ({@link #onDiskFull}).
 */
public final class Failures {

    /** The mod's logger name; {@code ModInfo.NAME}. */
    public static final String LOGGER_NAME = "DRT Companion";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    /** The least time between two log lines of one {@link #boundary} place. */
    static final long RATE_MS = 60_000;

    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentMap<String, long[]> LAST = new ConcurrentHashMap<>();

    private static volatile boolean diskFull;
    private static volatile Consumer<Path> diskFullHook = p -> {};

    /** A file read or write failed: logged once per file at WARN, and a full disk pauses capture. */
    public static void io(Path file, IOException e) {
        if (isDiskFull(e)) {
            if (!diskFull) {
                diskFull = true;
                LOG.warn("Disk full while writing {}: capture is paused until it is switched on again", file);
                diskFullHook.accept(file);
            }
            return;
        }
        if (LOGGED.add(file.toAbsolutePath().toString())) LOG.warn("{}: {}", file, e.toString());
    }

    /** True for the "no space left" failure ({@code ENOSPC}; Windows words it differently). */
    public static boolean isDiskFull(IOException e) {
        String m = e.getMessage();
        if (m == null) return false;
        m = m.toLowerCase(Locale.ROOT);
        return m.contains("no space left on device") || m.contains("not enough space on the disk");
    }

    /** True while the disk is full: the log writers drop their rows instead of failing on each. */
    public static boolean paused() {
        return diskFull;
    }

    /** Capture is switched on again: the next failed write reports a full disk anew. */
    public static void resume() {
        diskFull = false;
    }

    /** Sets what happens, once, when the disk is full (the client entry point pauses capture and shows a toast). */
    public static void onDiskFull(Consumer<Path> hook) {
        diskFullHook = hook;
    }

    /** Something outside a file failed once for this {@code what} (a damaged row of bundled data, say): logged once at WARN. */
    public static void skipped(String what, Throwable e) {
        if (LOGGED.add(what)) LOG.warn("{}: {}", what, e.toString());
    }

    /** Something the mod did on its own that the owner may want to find in the log afterwards (a clean-up that deleted files): logged every time at INFO. */
    public static void info(String message) {
        LOG.info("{}", message);
    }

    /** Something was changed or dropped on load (a migration step that discards rows, say): logged once per message at WARN. */
    public static void note(String message) {
        if (LOGGED.add(message)) LOG.warn("{}", message);
    }

    /**
     * A mixin or event handler failed and the game goes on: logged at WARN with the stack trace, the first time and then at most once
     * a minute for this {@code where}, with the number of failures left out in between.
     */
    public static void boundary(String where, Throwable t) {
        long now = System.currentTimeMillis();
        long[] st = LAST.computeIfAbsent(where, k -> new long[] {0, 0});
        long skippedBefore;
        synchronized (st) {
            if (st[0] != 0 && now - st[0] < RATE_MS) {
                st[1]++;
                return;
            }
            st[0] = now;
            skippedBefore = st[1];
            st[1] = 0;
        }
        if (skippedBefore == 0) LOG.warn("{} failed", where, t);
        else LOG.warn("{} failed ({} more failures not logged)", where, skippedBefore, t);
    }

    /** For tests: forgets what was logged and the disk-full state. */
    public static void reset() {
        LOGGED.clear();
        LAST.clear();
        diskFull = false;
        diskFullHook = p -> {};
    }

    private Failures() {}
}
