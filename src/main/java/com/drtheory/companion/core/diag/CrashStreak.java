package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.io.AtomicFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * How many launches in a row ended in a crash while the mod was loaded ({@code core/diag/crash-streak.txt}, one number). A
 * launch counts when {@link RunningLock} found the lock of the previous one still there; a clean stop before it resets to 0. Two
 * in a row make {@link #offerSafeMode}. The lock does not say which code crashed, so "involved DRT" is read as "the mod was
 * loaded"; the offer says so and never starts safe mode by itself.
 */
public final class CrashStreak {

    public static final String FILE = "crash-streak.txt";
    /** The streak at which safe mode is offered. */
    public static final int OFFER_AT = 2;

    private final Path file;

    public CrashStreak(Path dir) {
        this.file = dir.resolve(FILE);
    }

    /** Records how the previous launch ended ({@code crashed}: its lock was left behind); returns the streak now. Never throws. */
    public int record(boolean crashed) {
        int n = crashed ? count() + 1 : 0;
        write(n);
        return n;
    }

    /** The streak on file (0 when there is none or it is not a number). */
    public int count() {
        try {
            return Math.max(
                    0,
                    Integer.parseInt(
                            Files.readString(file, StandardCharsets.UTF_8).trim()));
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** Forgets the streak (the player dismissed the offer, or went to safe mode). */
    public void reset() {
        write(0);
    }

    /** Whether a streak of {@code n} earns the offer of safe mode. */
    public static boolean offerSafeMode(int n) {
        return n >= OFFER_AT;
    }

    private void write(int n) {
        try {
            Files.createDirectories(file.getParent());
            AtomicFiles.write(file, (n + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            // no streak this launch; the offer is only a convenience
        }
    }
}
