package com.drtheory.companion.core.io;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one way the mod replaces a file: the bytes go to a uniquely named temp file in the target's folder, which is then
 * moved over the target (atomic move; a plain replace where the file system has no atomic move, or on Windows when the
 * target is held open). A crash leaves the old file or the new one, never half of either, and two threads saving the
 * same file never share a temp file.
 *
 * <p>Temp files are named {@code <target>.atomic-<number>.tmp}; {@link #cleanStale} removes only files of that shape.
 */
public final class AtomicFiles {

    /** The temp name: the target's name, {@code .atomic-}, a number, {@code .tmp}. */
    static final Pattern TEMP_NAME = Pattern.compile(".+\\.atomic-\\d+\\.tmp");

    /** A temp file older than this is the leftover of a crash. */
    static final long STALE_MS = 24L * 60 * 60 * 1000;

    /** Writes the bytes of a file to the stream it is handed. */
    @FunctionalInterface
    public interface Body {
        void writeTo(OutputStream out) throws IOException;
    }

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion");

    private static final Set<Path> CLEANED = ConcurrentHashMap.newKeySet();

    /** Files a newer jar wrote: kept as they are for the rest of the session ({@link #freeze}). */
    private static final Set<Path> FROZEN = ConcurrentHashMap.newKeySet();

    /** Replaces {@code f} with {@code text} (UTF-8), creating its folder. */
    public static void write(File f, String text) throws IOException {
        write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    /** Replaces {@code f} with {@code text} (UTF-8); false when it could not be written (logged once for the file). */
    public static boolean tryWrite(File f, String text) {
        try {
            write(f, text);
            return true;
        } catch (IOException e) {
            return false; // write() has logged it
        }
    }

    /** {@link #writeLines}, with the failure logged once for the file instead of thrown; false when it could not be written. */
    public static boolean tryWriteLines(File f, List<String> lines) {
        try {
            writeLines(f, lines);
            return true;
        } catch (IOException e) {
            return false; // write() has logged it
        }
    }

    /** Replaces {@code f} with the lines, each ended by the system line separator as {@link Files#write(Path, Iterable, java.nio.file.OpenOption...)} does. */
    public static void writeLines(File f, List<String> lines) throws IOException {
        write(f.toPath(), out -> {
            byte[] sep = System.lineSeparator().getBytes(StandardCharsets.UTF_8);
            for (String line : lines) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
                out.write(sep);
            }
        });
    }

    /** Replaces {@code f} with {@code bytes}, creating its folder. */
    public static void write(Path f, byte[] bytes) throws IOException {
        write(f, out -> out.write(bytes));
    }

    /** Replaces {@code f} with what {@code body} writes. The temp file is removed when anything fails. */
    public static void write(Path f, Body body) throws IOException {
        if (FROZEN.contains(f.toAbsolutePath().normalize()))
            throw new IOException(
                    "not written: the file was written by a newer DRT Companion and is read-only this session");
        Path tmp = createTemp(f);
        try {
            try (OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.WRITE)) {
                body.writeTo(out);
            }
            commit(tmp, f);
        } catch (IOException | RuntimeException e) {
            discard(tmp);
            if (e instanceof IOException io) Failures.io(f, io);
            throw e;
        }
    }

    /** A new empty temp file in the folder of {@code target} (created if needed), for a caller that streams into it and then calls {@link #commit}. */
    public static Path createTemp(Path target) throws IOException {
        Path abs = through(target.toAbsolutePath());
        Path dir = abs.getParent();
        Files.createDirectories(dir);
        cleanStaleOnce(dir);
        String prefix = abs.getFileName() + ".atomic-";
        for (int tries = 0; ; tries++) {
            Path tmp = dir.resolve(
                    prefix + Long.toUnsignedString(ThreadLocalRandom.current().nextLong()) + ".tmp");
            try {
                return Files.createFile(tmp);
            } catch (FileAlreadyExistsException e) {
                if (tries >= 10) throw e;
            }
        }
    }

    /** Moves the finished temp file over {@code target}; when that is a symbolic link, over the file it points at, so the link stays. */
    public static void commit(Path tmp, Path target) throws IOException {
        commit(tmp, target, Files::move);
    }

    /** The file move, replaceable in tests. */
    @FunctionalInterface
    interface Mover {
        void move(Path from, Path to, CopyOption... options) throws IOException;
    }

    /** The file a symbolic link points at (the link itself is kept, as {@link Files#write} would have done); any other path as it is. */
    private static Path through(Path p) throws IOException {
        if (!Files.isSymbolicLink(p)) return p;
        try {
            return p.toRealPath();
        } catch (IOException dangling) {
            return p.resolveSibling(Files.readSymbolicLink(p)).normalize();
        }
    }

    static void commit(Path tmp, Path target0, Mover mover) throws IOException {
        Path target = through(target0.toAbsolutePath());
        try {
            mover.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException | AccessDeniedException e) {
            mover.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Deletes a temp file, ignoring failure. */
    public static void discard(Path tmp) {
        try {
            Files.deleteIfExists(tmp);
        } catch (IOException ignored) {
            // cleanStale removes it a day later
        }
    }

    /** The text of {@code f} (UTF-8); null when there is no such file, or when it cannot be read (it is then kept by {@link #quarantine}). */
    public static String readText(File f) {
        return readText(f, true);
    }

    /** With {@code strict} false a byte that is not UTF-8 reads as U+FFFD instead of making the file unreadable. */
    private static String readText(File f, boolean strict) {
        if (!f.isFile()) return null;
        try {
            if (strict) return Files.readString(f.toPath(), StandardCharsets.UTF_8);
            return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            quarantine(f, e);
            return null;
        }
    }

    /**
     * Loads a file that holds data the player made: {@code parse} reads the text and throws a {@link RuntimeException} when it
     * is not what it should be. A missing file gives {@code empty}; so does one that cannot be read or parsed, after it has been
     * kept as {@code <name>.bad-<epoch ms>}, so the next save does not destroy it.
     */
    public static <T> T load(File f, Function<String, T> parse, Supplier<T> empty) {
        return load(f, true, parse, empty);
    }

    /** {@link #load}, but a byte that is not UTF-8 reads as U+FFFD, so the file is kept as {@code .bad-<epoch>} only when {@code parse} fails. */
    public static <T> T loadLenient(File f, Function<String, T> parse, Supplier<T> empty) {
        return load(f, false, parse, empty);
    }

    private static <T> T load(File f, boolean strict, Function<String, T> parse, Supplier<T> empty) {
        String text = readText(f, strict);
        if (text == null) return empty.get();
        try {
            return parse.apply(text);
        } catch (RuntimeException e) {
            quarantine(f, e);
            return empty.get();
        }
    }

    /**
     * Moves a file that exists but cannot be read or parsed to {@code <name>.bad-<epoch ms>} and logs it once, before anything
     * writes there. Returns where it went, or null when it could not be moved (also logged).
     */
    public static Path quarantine(File f, Exception cause) {
        Path from = f.toPath();
        long stamp = System.currentTimeMillis();
        try {
            Path to;
            do to = from.resolveSibling(from.getFileName() + ".bad-" + stamp++);
            while (Files.exists(to));
            Files.move(from, to);
            LOG.warn(LogTag.CORE + "{} could not be read ({}); kept as {}", from, cause, to.getFileName());
            return to;
        } catch (IOException e) {
            LOG.warn(
                    LogTag.CORE + "{} could not be read ({}) and could not be set aside: {}",
                    from,
                    cause,
                    e.toString());
            return null;
        }
    }

    /** Copies a readable file that is about to be rewritten in another shape to {@code <name>.bak}, so the old text survives; failure is ignored. */
    public static void keepBackup(File f) {
        try {
            Files.copy(f.toPath(), new File(f.getPath() + ".bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Failures.io(f.toPath(), e);
        }
    }

    /**
     * Keeps a file that a one-off clean-up is about to change as {@code <name>.<tag>.bak}, once: an existing backup is never replaced. Returns
     * whether the backup exists afterwards; a clean-up changes nothing when it does not.
     */
    public static boolean keepTaggedBackup(File f, String tag) {
        File bak = new File(f.getPath() + "." + tag + ".bak");
        if (bak.exists()) return true;
        try {
            Files.copy(f.toPath(), bak.toPath());
            LOG.info(LogTag.CORE + "{} is cleaned up; the old file is kept as {}", f.getName(), bak.getName());
            return true;
        } catch (IOException e) {
            Failures.io(f.toPath(), e);
            return false;
        }
    }

    /**
     * Keeps a readable file that is about to be rewritten in a newer version as {@code <name>.v<N>.bak} ({@code N} the version it is at), once:
     * an existing backup of that version is never replaced, so it stays the file as the older jar left it. Returns whether a copy was made.
     */
    public static boolean keepVersionBackup(File f, int version) {
        File bak = new File(f.getPath() + ".v" + version + ".bak");
        if (bak.exists()) return false;
        try {
            Files.copy(f.toPath(), bak.toPath());
            LOG.info(
                    LogTag.CORE + "{} is rewritten in a newer version; the old file is kept as {}",
                    f.getName(),
                    bak.getName());
            return true;
        } catch (IOException e) {
            Failures.io(f.toPath(), e);
            return false;
        }
    }

    /**
     * A file written by a newer jar (its {@code version} is above what this one knows) is read as far as it can be and then left alone:
     * a copy is kept as {@code <name>.v<N>.bak} (never replaced), the drop is logged once, and every write to it is refused for the rest
     * of the session, because this jar would write the lower stamp and lose the keys it does not know. Edits made meanwhile stay in memory.
     */
    public static void freeze(File f, int version) {
        keepVersionBackup(f, version);
        if (FROZEN.add(f.toPath().toAbsolutePath().normalize()))
            Failures.note(f.getName() + " was written by a newer DRT Companion (version " + version
                    + "): it is read-only this session, a copy is kept as " + f.getName() + ".v" + version + ".bak");
    }

    /** For tests: whether {@link #freeze} was applied to the file. */
    public static boolean isFrozen(File f) {
        return FROZEN.contains(f.toPath().toAbsolutePath().normalize());
    }

    /** For tests: lifts every {@link #freeze}. */
    public static void unfreezeAll() {
        FROZEN.clear();
    }

    /** Runs {@link #cleanStale} the first time a folder is written to in this session. */
    private static void cleanStaleOnce(Path dir) {
        if (CLEANED.add(dir)) cleanStale(dir, System.currentTimeMillis());
    }

    /** Removes the temp files of this class's naming pattern that are older than a day; every other file stays. Returns how many went. */
    public static int cleanStale(Path dir, long nowMs) {
        int removed = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            for (Path p : files) {
                if (!TEMP_NAME.matcher(p.getFileName().toString()).matches()) continue;
                try {
                    FileTime t = Files.getLastModifiedTime(p);
                    if (Files.isRegularFile(p) && nowMs - t.toMillis() > STALE_MS) {
                        Files.delete(p);
                        removed++;
                    }
                } catch (IOException ignored) {
                    // in use or already gone
                }
            }
        } catch (IOException ignored) {
            // no folder yet
        }
        return removed;
    }

    private AtomicFiles() {}
}
