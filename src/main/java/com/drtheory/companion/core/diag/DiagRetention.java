package com.drtheory.companion.core.diag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Keeps the per-launch files within limits: at most 10 launches, 14 days and 50 MB in total. */
public final class DiagRetention {

    /** The most launch files kept, the new launch's included. */
    public static final int MAX_FILES = 10;

    /** The oldest file kept, in milliseconds. */
    public static final long MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000;

    /** The most bytes kept in total. */
    public static final long MAX_BYTES = 50L * 1024 * 1024;

    private DiagRetention() {}

    /** The start-up prune: leaves room for the file of the launch that begins now. */
    public static int atStart(Path dir, long now) {
        return prune(dir, now, MAX_FILES - 1, MAX_AGE_MS, MAX_BYTES);
    }

    /**
     * Deletes the files of {@code dir} that are older than {@code maxAgeMs}, then all but the newest {@code maxFiles}, then the
     * oldest until the rest fit in {@code maxBytes}. The age is the modification time. Returns how many were deleted.
     */
    public static int prune(Path dir, long now, int maxFiles, long maxAgeMs, long maxBytes) {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> p.getFileName().toString().endsWith(".jsonl") && Files.isRegularFile(p))
                    .forEach(files::add);
        } catch (IOException e) {
            return 0;
        }
        files.sort(Comparator.comparingLong(DiagRetention::modified).reversed());
        int deleted = 0;
        long total = 0;
        int kept = 0;
        for (Path p : files) {
            long size = size(p);
            boolean drop = now - modified(p) > maxAgeMs || kept >= maxFiles || total + size > maxBytes;
            if (drop && delete(p)) {
                deleted++;
            } else if (!drop) {
                kept++;
                total += size;
            }
        }
        return deleted;
    }

    private static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    private static boolean delete(Path p) {
        try {
            Files.deleteIfExists(p);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
