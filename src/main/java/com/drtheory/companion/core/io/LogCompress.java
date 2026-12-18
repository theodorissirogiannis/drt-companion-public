package com.drtheory.companion.core.io;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Compresses closed {@code .jsonl} logs to {@code .jsonl.gz} next to them (3.1.3). A file is closed when nothing wrote to it for {@link #AFTER_MS} (its
 * modification time), and it is not under one of the {@code open} folders (the running debug session, today's day). The compressed copy is written under a
 * temporary name, read back whole (the gzip trailer's CRC and length are checked), and only then moved into place and the original deleted; if the original
 * changed meanwhile the copy is dropped and the original stays. {@link Jsonl} reads either form under the plain name.
 */
public final class LogCompress {

    /** A log nothing wrote to for this long is closed. */
    public static final long AFTER_MS = 2 * 86_400_000L;

    /** What a pass did. */
    public record Result(int files, long bytesBefore, long bytesAfter) {}

    /**
     * Compresses every closed {@code .jsonl} under {@code root} (links are not followed); {@code log} gets one line per file.
     *
     * @param open folders (or files) that are being written and are left alone
     */
    public static Result compressTree(Path root, long nowMs, Collection<Path> open, Consumer<String> log) {
        long[] sum = {0, 0, 0};
        if (!Files.isDirectory(root)) return new Result(0, 0, 0);
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    String n = f.getFileName().toString();
                    if (n.endsWith(".gz.tmp")) {
                        deleteQuietly(f); // a pass that was cut short
                        return FileVisitResult.CONTINUE;
                    }
                    if (!a.isRegularFile()
                            || !n.endsWith(".jsonl")
                            || nowMs - a.lastModifiedTime().toMillis() < AFTER_MS) return FileVisitResult.CONTINUE;
                    Path abs = f.toAbsolutePath().normalize();
                    for (Path o : open)
                        if (abs.startsWith(o.toAbsolutePath().normalize())) return FileVisitResult.CONTINUE;
                    if (Thread.currentThread().isInterrupted()) return FileVisitResult.TERMINATE;
                    long after = compress(f);
                    if (after >= 0) {
                        sum[0]++;
                        sum[1] += a.size();
                        sum[2] += after;
                        log.accept("Compressed " + f + " (" + a.size() + " to " + after + " bytes)");
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path f, IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            Failures.skipped("compressing under " + root, e);
        }
        return new Result((int) sum[0], sum[1], sum[2]);
    }

    /** Compresses one file; returns the size of the {@code .gz}, or -1 when the file was left as it is (it changed, or something failed). */
    static long compress(Path src) {
        Path gz = src.resolveSibling(src.getFileName() + Jsonl.GZ);
        Path tmp = src.resolveSibling(src.getFileName() + ".gz.tmp");
        try {
            long size = Files.size(src);
            long mtime = Files.getLastModifiedTime(src).toMillis();
            try (InputStream in = Files.newInputStream(src);
                    OutputStream out = new GZIPOutputStream(Files.newOutputStream(tmp), 1 << 16)) {
                in.transferTo(out);
            }
            long read;
            try (InputStream back = new GZIPInputStream(
                    Files.newInputStream(tmp), 1 << 16)) { // reads to the trailer: a CRC or length mismatch throws
                read = back.transferTo(OutputStream.nullOutputStream());
            }
            synchronized (Jsonl.lockFor(src)) {
                if (read != size
                        || Files.size(src) != size
                        || Files.getLastModifiedTime(src).toMillis() != mtime) {
                    Files.deleteIfExists(tmp);
                    return -1;
                }
                Files.move(tmp, gz, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                Files.delete(src);
            }
            return Files.size(gz);
        } catch (IOException | RuntimeException e) {
            deleteQuietly(tmp);
            Failures.skipped("compressing " + src, e);
            return -1;
        }
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            // left for the next pass
        }
    }

    private LogCompress() {}
}
