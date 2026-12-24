package com.drtheory.companion.core.io;

import com.drtheory.companion.core.id.Id;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

    /** How serious a reported event is (the diagnostics map it to their own severity). */
    public enum Level {
        INFO,
        WARN
    }

    /** Where the reports are copied to: the diagnostics installs itself here ({@code core.io} does not know it). */
    @FunctionalInterface
    public interface Sink {
        void emit(Id module, Level level, String kind, String event, String msg, Throwable t, Object... args);
    }

    private static volatile Sink sink = (m, l, k, e, msg, t, a) -> {};

    /** Sets where the reports are copied to ({@code null}: nowhere). */
    public static void sink(Sink s) {
        sink = s == null ? (m, l, k, e, msg, t, a) -> {} : s;
    }

    /** A failure report must never fail: the sink's own failure is dropped. */
    private static void emit(
            Id module, Level level, String kind, String event, String msg, Throwable t, Object... args) {
        try {
            sink.emit(module, level, kind, event, msg, t, args);
        } catch (RuntimeException e) {
            // nothing else to tell
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    private static final Id CORE = Id.of("core");

    /** The least time between two log lines of one {@link #boundary} place. */
    static final long RATE_MS = 60_000;

    /** The most places / files / messages remembered at once; the least recently used is forgotten first. */
    static final int MAX_KEYS = 1_024;

    /** The most warning lines one launch writes; one line then says the rest is suppressed. */
    static final int MAX_LINES = 500;

    private static final Set<String> LOGGED = Collections.newSetFromMap(lru());
    private static final Map<String, long[]> LAST = lru();
    private static int lines;

    private static <V> Map<String, V> lru() {
        return Collections.synchronizedMap(new LinkedHashMap<String, V>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > MAX_KEYS;
            }
        });
    }

    /** Whether one more warning line may be written; the first refusal writes the "suppressed" line. */
    private static synchronized boolean allowLine() {
        lines++;
        if (lines == MAX_LINES + 1) {
            LOG.warn(LogTag.CORE + "More than {} warnings this launch: further failures are not logged", MAX_LINES);
        }
        return lines <= MAX_LINES;
    }

    private static volatile boolean diskFull;
    private static volatile Consumer<Path> diskFullHook = p -> {};

    /** A file read or write failed: logged once per file at WARN, and a full disk pauses capture. */
    public static void io(Path file, IOException e) {
        if (isDiskFull(e)) {
            if (!diskFull) {
                diskFull = true;
                LOG.warn(
                        LogTag.CORE + "Disk full while writing {}: capture is paused until it is switched on again",
                        file);
                emit(CORE, Level.WARN, "io", "io.disk_full", "Disk full while writing {}", e, file);
                diskFullHook.accept(file);
            }
            return;
        }
        if (LOGGED.add(file.toAbsolutePath().toString()) && allowLine()) {
            LOG.warn(LogTag.CORE + "{}: {}", file, e.toString());
            emit(CORE, Level.WARN, "io", "io.failed", "File failed: {}", e, file);
        }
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
        if (LOGGED.add(what) && allowLine()) {
            LOG.warn(LogTag.CORE + "{}: {}", what, e.toString());
            emit(CORE, Level.WARN, "parser", "load.skipped", "{}", e, what);
        }
    }

    /** Something the mod did on its own that the owner may want to find in the log afterwards (a clean-up that deleted files): logged every time at INFO. */
    public static void info(String message) {
        LOG.info(LogTag.CORE + "{}", message);
        emit(CORE, Level.INFO, "lifecycle", "cleanup", "{}", null, message);
    }

    /** Something was changed or dropped on load (a migration step that discards rows, say): logged once per message at WARN. */
    public static void note(String message) {
        if (LOGGED.add(message) && allowLine()) {
            LOG.warn(LogTag.CORE + "{}", message);
            emit(CORE, Level.WARN, "init", "load.note", "{}", null, message);
        }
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
        if (!allowLine()) return;
        String area = LogTag.areaOf(where);
        String tag = LogTag.prefix(area);
        emit(
                Id.isValid("drtcompanion:" + area) ? Id.of(area) : CORE,
                Level.WARN,
                "hook",
                "boundary.failed",
                "{} failed",
                t,
                where);
        if (skippedBefore == 0) LOG.warn(tag + "{} failed", where, t);
        else LOG.warn(tag + "{} failed ({} more failures not logged)", where, skippedBefore, t);
    }

    /** For tests: how many places and messages are remembered, and how many warning lines were counted. */
    static int[] sizes() {
        return new int[] {LOGGED.size(), LAST.size(), lines};
    }

    /** For tests: forgets what was logged and the disk-full state. */
    public static void reset() {
        LOGGED.clear();
        LAST.clear();
        synchronized (Failures.class) {
            lines = 0;
        }
        diskFull = false;
        diskFullHook = p -> {};
    }

    private Failures() {}
}
