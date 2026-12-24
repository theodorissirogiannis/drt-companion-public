package com.drtheory.companion.core.diag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The sentinel of a running launch ({@code core/diag/running.lock}): created at start, deleted at a clean stop. One that is
 * still there at the next start (and whose process is gone) means the previous launch ended without stopping cleanly. It
 * holds the launch id and the process id, as two lines; nothing else.
 */
public final class RunningLock {

    public static final String FILE = "running.lock";

    private final Path file;

    public RunningLock(Path dir) {
        this.file = dir.resolve(FILE);
    }

    /**
     * Writes the lock for {@code launch}; the answer is the launch id of an earlier launch that did not stop cleanly, if a
     * lock was left behind by a process that is no longer running. Never throws.
     */
    public Optional<String> acquire(String launch, long pid) {
        Optional<String> crashed = Optional.empty();
        try {
            crashed = previous();
            Files.createDirectories(file.getParent());
            Files.writeString(file, launch + "\n" + pid + "\n", StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            // no sentinel this launch; the diagnostics file remains
        }
        return crashed;
    }

    private Optional<String> previous() throws IOException {
        if (!Files.isRegularFile(file)) return Optional.empty();
        String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R");
        String id = lines.length > 0 && !lines[0].isBlank() ? lines[0].trim() : "unknown";
        if (lines.length > 1 && alive(lines[1].trim())) return Optional.empty(); // another game still runs
        return Optional.of(id);
    }

    private static boolean alive(@Nullable String pid) {
        try {
            return pid != null
                    && ProcessHandle.of(Long.parseLong(pid))
                            .map(ProcessHandle::isAlive)
                            .orElse(false)
                    && Long.parseLong(pid) != ProcessHandle.current().pid();
        } catch (NumberFormatException | SecurityException e) {
            return false;
        }
    }

    /** Deletes the lock: the launch stops cleanly. Never throws. */
    public void release() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException e) {
            // a stale lock reads as a crash next time; nothing better to do
        }
    }
}
