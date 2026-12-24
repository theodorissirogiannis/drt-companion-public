package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.config.ModuleOverlay;
import com.drtheory.companion.core.io.AtomicFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Safe mode: every module is held off for the launch ({@link ModuleOverlay}); the switches in the config file are never
 * touched, so the next normal launch has the modules as the player left them. Started by {@code -Ddrtcompanion.safe=true}, or
 * by the one-launch flag file {@code core/diag/safe-mode.txt} (written from Diagnostics, deleted at the start it applies to).
 * Never entered on its own: the offer after repeated crashes is only an issue the player acts on.
 */
public final class SafeMode {

    /** The system property {@code drtcompanion.safe} (split so the lang-key scan does not read it as a key). */
    public static final String PROPERTY = "drtcompanion" + ".safe";

    public static final String FLAG = "safe-mode.txt";

    private static volatile boolean active;
    private static volatile boolean byProperty;

    private SafeMode() {}

    /** Reads the property and the flag file of {@code dir} (consuming the file) and, when either asks for it, holds every module off. */
    public static void start(Path dir) {
        byProperty = Boolean.getBoolean(PROPERTY);
        active = consume(dir, byProperty);
        if (active) ModuleOverlay.holdAll();
    }

    /** Whether this launch asks for safe mode: {@code property}, or a flag file in {@code dir}, which is deleted. Never throws. */
    public static boolean consume(Path dir, boolean property) {
        boolean flagged = Files.isRegularFile(dir.resolve(FLAG));
        if (flagged) {
            try {
                Files.deleteIfExists(dir.resolve(FLAG));
            } catch (IOException | RuntimeException e) {
                // a flag that cannot be deleted would repeat; nothing better to do
            }
        }
        return property || flagged;
    }

    /** Whether the launch runs in safe mode. */
    public static boolean active() {
        return active;
    }

    /** Whether it was started by the system property (it cannot be left from the game; the option has to go). */
    public static boolean byProperty() {
        return byProperty;
    }

    /** Asks for safe mode at the next launch only. Returns false when the flag could not be written. */
    public static boolean requestNextLaunch(Path dir) {
        try {
            Files.createDirectories(dir);
            AtomicFiles.write(dir.resolve(FLAG), "safe\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Takes back a request for the next launch (the flag file). */
    public static void cancelRequest(Path dir) {
        try {
            Files.deleteIfExists(dir.resolve(FLAG));
        } catch (IOException | RuntimeException e) {
            // nothing better to do
        }
    }

    /** Forgets the launch's state (tests). */
    public static void end() {
        active = false;
        byProperty = false;
        ModuleOverlay.clear();
    }
}
