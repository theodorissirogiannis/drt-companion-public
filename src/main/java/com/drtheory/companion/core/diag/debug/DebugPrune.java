package com.drtheory.companion.core.diag.debug;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.LogCompress;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The size limit of the data folder (D3.7, Q20): debug sessions older than a number of days are deleted, on launch and on the Settings
 * button; closed logs are compressed, and the debug sessions together are kept under a size cap (3.1.3). A "debug session" is a folder {@code debug/<ts>/}, or the whole {@code outside-runs/<day>/debug/} folder (the capture writes its jsonl
 * files straight into it; its age is the end of that day, and a {@code <ts>} folder inside one counts on its own); the debug data inside a saved run
 * ({@code runs/<id>/}) goes only when the run is deleted, and nothing else is looked at. A session's age is counted from its own start
 * time ({@code session.json}, the folder name when it has none; the end of the day for a day's {@code debug/}), never from the folder's modification time; the open session is never
 * deleted. Every deletion is reported through {@code log} with the folder and its size.
 */
public final class DebugPrune {

    public static final long DAY_MS = 86_400_000L;

    /** A session folder: where it is ({@code label}, relative to the data folder, '/' separated) and what {@link DebugSessions} read of it. */
    public record Folder(File dir, String label, DebugSessions.Info info) {}

    /** What a deletion removed. */
    public record Pruned(int folders, long bytes) {}

    /** The two sizes the Settings page shows: all of {@code outside-runs/} and all of {@code debug/}. */
    public record Usage(long outsideRuns, long debug) {}

    /** What the Settings page shows: the sizes and how much the button would delete now. */
    public record Measured(Usage usage, int oldFolders, long oldBytes) {}

    /** Measures for the Settings page ({@link #usage} and the {@link #older} sessions with their sizes); walks the folders: not for the client thread. */
    public static Measured measure(File dataDir, long nowMs, int days, Collection<File> open, ZoneId zone) {
        List<Folder> old = older(dataDir, nowMs, days, open, zone);
        long bytes = 0;
        for (Folder f : old) bytes += f.info().bytes();
        return new Measured(usage(dataDir), old.size(), bytes);
    }

    /** Every debug session folder under the data folder, in no particular order. */
    public static List<Folder> folders(File dataDir, ZoneId zone) {
        List<Folder> out = new ArrayList<>();
        add(out, new File(dataDir, "debug"), "debug", zone);
        File[] days = new File(dataDir, "outside-runs").listFiles(File::isDirectory);
        if (days != null) for (File day : days) addDay(out, day, zone);
        return out;
    }

    /**
     * {@code outside-runs/<day>/debug/}: the capture writes its jsonl files straight into it, so the whole folder is one session whose
     * age is the end of that day ({@code <day> + 1} in {@code zone}); a day name that is not a strict {@code yyyy-MM-dd} is never
     * listed. A folder that holds no file of its own but {@code <ts>} sub-folders lists those as sessions.
     */
    private static void addDay(List<Folder> out, File day, ZoneId zone) {
        File debug = new File(day, "debug");
        File[] kids = debug.listFiles();
        if (kids == null) return;
        boolean flat = false;
        for (File k : kids)
            if (!k.isDirectory()) {
                flat = true;
                break;
            }
        String label = "outside-runs/" + day.getName() + "/debug";
        if (!flat) {
            add(out, debug, label, zone);
            return;
        }
        long end;
        try {
            end = LocalDate.parse(day.getName())
                    .plusDays(1)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli();
        } catch (DateTimeParseException e) {
            return;
        }
        out.add(new Folder(debug, label, new DebugSessions.Info("debug", end, end, sizeOf(debug))));
    }

    private static void add(List<Folder> out, File root, String rootLabel, ZoneId zone) {
        for (DebugSessions.Info i : DebugSessions.listIn(root, zone))
            out.add(new Folder(new File(root, i.name()), rootLabel + "/" + i.name(), i));
    }

    /**
     * The sessions that started more than {@code days} days before {@code nowMs} (exactly {@code days} days old is kept), without the
     * ones in {@code open}.
     */
    public static List<Folder> older(File dataDir, long nowMs, int days, Collection<File> open, ZoneId zone) {
        long limit = nowMs - days * DAY_MS;
        List<Path> keep = new ArrayList<>();
        for (File f : open) keep.add(f.toPath().toAbsolutePath().normalize());
        List<Folder> out = new ArrayList<>();
        for (Folder f : folders(dataDir, zone)) {
            if (f.info().startMs() >= limit) continue;
            Path dir = f.dir().toPath().toAbsolutePath().normalize();
            if (keep.stream().anyMatch(k -> k.startsWith(dir)))
                continue; // the open session, or a folder it writes into
            out.add(f);
        }
        return out;
    }

    /** Deletes the folders (a link inside one is removed, never followed) and logs each: folder, size, start. */
    public static Pruned delete(Collection<Folder> folders, Consumer<String> log) {
        int n = 0;
        long bytes = 0;
        for (Folder f : folders) {
            long size = sizeOf(f.dir());
            if (!deleteTree(f.dir())) {
                log.accept("Could not delete the debug session " + f.label() + " completely (" + human(size) + ")");
                continue;
            }
            n++;
            bytes += size;
            log.accept("Deleted the debug session " + f.label() + " (" + human(size) + "), started "
                    + java.time.Instant.ofEpochMilli(f.info().startMs()));
        }
        return new Pruned(n, bytes);
    }

    /** {@link #older} then {@link #delete}. */
    public static Pruned prune(
            File dataDir, long nowMs, int days, Collection<File> open, ZoneId zone, Consumer<String> log) {
        return delete(older(dataDir, nowMs, days, open, zone), log);
    }

    /**
     * The launch clean-up, on a low-priority daemon thread: the sessions older than {@link Settings#DEBUG_KEEP_DAYS} (when {@link Settings#DEBUG_PRUNE_AUTO} is
     * on), then the closed logs compressed ({@link Settings#COMPRESS_LOGS}), then the oldest sessions deleted while all of them are over the size cap
     * ({@link Settings#DEBUG_MAX_MB}).
     */
    public static void pruneOnLaunch(File dataDir) {
        boolean prune = Settings.DEBUG_PRUNE_AUTO.get();
        int days = Settings.DEBUG_KEEP_DAYS.get();
        boolean compress = Settings.COMPRESS_LOGS.get();
        long cap = capBytes();
        background("drt-debug-prune", () -> {
            List<File> open = openSessions();
            if (prune) {
                Pruned p =
                        prune(dataDir, System.currentTimeMillis(), days, open, ZoneId.systemDefault(), Failures::info);
                if (p.folders() > 0)
                    Failures.info("Debug clean-up: deleted " + p.folders() + " sessions older than " + days + " days, "
                            + human(p.bytes()));
            }
            if (compress) compressClosed(dataDir, System.currentTimeMillis(), open, Failures::info);
            capTo(dataDir, cap, open, ZoneId.systemDefault(), Failures::info);
        });
    }

    /** After a debug session ended: deletes the oldest sessions while all of them are over the cap, on a low-priority daemon thread. */
    public static void capAsync(File dataDir) {
        if (dataDir == null) return;
        long cap = capBytes();
        if (cap <= 0) return;
        background("drt-debug-cap", () -> capTo(dataDir, cap, openSessions(), ZoneId.systemDefault(), Failures::info));
    }

    /** The setting in bytes; 0 = no cap. */
    public static long capBytes() {
        return Settings.DEBUG_MAX_MB.get() * (1L << 20);
    }

    private static volatile Supplier<DebugSessions.Session> current = () -> null;

    /** Where the running session is found, so a prune never touches its folder ({@code DebugStore} sets it; none runs before it does). */
    public static void currentSession(Supplier<DebugSessions.Session> source) {
        current = source;
    }

    private static List<File> openSessions() {
        List<File> open = new ArrayList<>();
        DebugSessions.Session cur = current.get();
        if (cur != null) open.add(cur.dir());
        return open;
    }

    private static void background(String name, Runnable r) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /**
     * Compresses the closed {@code .jsonl} files of the debug sessions and of the day folders ({@link LogCompress}); the open session and files written
     * to in the last two days are left alone. Run folders ({@code runs/}) are not touched.
     */
    public static LogCompress.Result compressClosed(
            File dataDir, long nowMs, Collection<File> open, Consumer<String> log) {
        List<Path> keep = new ArrayList<>();
        for (File f : open) keep.add(f.toPath());
        int files = 0;
        long before = 0, after = 0;
        for (String top : new String[] {"debug", "outside-runs"}) {
            LogCompress.Result r = LogCompress.compressTree(new File(dataDir, top).toPath(), nowMs, keep, log);
            files += r.files();
            before += r.bytesBefore();
            after += r.bytesAfter();
        }
        if (files > 0) Failures.info("Compressed " + files + " closed logs: " + human(before) + " to " + human(after));
        return new LogCompress.Result(files, before, after);
    }

    /**
     * The sessions to delete so that all debug sessions together fit {@code capBytes}: the oldest first (by start), never one in {@code open}; the
     * newest ones stay even when they alone are over the cap. Empty when {@code capBytes} is 0 (no cap) or they fit.
     */
    public static List<Folder> overCap(File dataDir, long capBytes, Collection<File> open, ZoneId zone) {
        List<Folder> out = new ArrayList<>();
        if (capBytes <= 0) return out;
        List<Folder> all = folders(dataDir, zone);
        long total = 0;
        for (Folder f : all) total += f.info().bytes();
        List<Path> keep = new ArrayList<>();
        for (File f : open) keep.add(f.toPath().toAbsolutePath().normalize());
        all.sort(Comparator.comparingLong((Folder f) -> f.info().startMs()).thenComparing(Folder::label));
        for (int i = 0; i < all.size() - 1; i++) { // the newest session stays, even when it alone is over the cap
            Folder f = all.get(i);
            if (total <= capBytes) break;
            Path dir = f.dir().toPath().toAbsolutePath().normalize();
            if (keep.stream().anyMatch(k -> k.startsWith(dir))) continue;
            out.add(f);
            total -= f.info().bytes();
        }
        return out;
    }

    /** {@link #overCap} then {@link #delete}. */
    public static Pruned capTo(File dataDir, long capBytes, Collection<File> open, ZoneId zone, Consumer<String> log) {
        return delete(overCap(dataDir, capBytes, open, zone), log);
    }

    /** The sizes of {@code outside-runs/} (debug folders inside it included) and {@code debug/}. Walks the folders: not for the client thread. */
    public static Usage usage(File dataDir) {
        return new Usage(sizeOf(new File(dataDir, "outside-runs")), sizeOf(new File(dataDir, "debug")));
    }

    /** Bytes in a file or folder (links are not followed); 0 when it does not exist. */
    public static long sizeOf(File f) {
        return DebugSessions.sizeOf(f);
    }

    private static boolean deleteTree(File dir) {
        try {
            Files.walkFileTree(dir.toPath(), new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                    if (e != null) throw e;
                    Files.delete(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            return false;
        }
        return !dir.exists();
    }

    /** "1.2 GB", "340.5 MB", "12 KB", "7 B". */
    public static String human(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.ROOT, "%.1f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ROOT, "%.1f MB", bytes / (double) (1L << 20));
        if (bytes >= 1L << 10) return (bytes >> 10) + " KB";
        return bytes + " B";
    }

    private DebugPrune() {}
}
