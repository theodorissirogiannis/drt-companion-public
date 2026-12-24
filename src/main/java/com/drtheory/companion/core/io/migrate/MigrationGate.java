package com.drtheory.companion.core.io.migrate;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * The 3.2.0 upgrade of the config and data folder. {@link #start} runs the unseen steps before anything reads the
 * data; the 3.2.0 marker is written by {@link #onCleanStop} only when this launch ran every step, showed the title
 * screen and stopped cleanly (a crash leaves the state pending). {@link #check} tells which state a folder is in.
 */
public final class MigrationGate {

    /** NONE_NEEDED: no data yet; PENDING: not yet confirmed by a clean launch; DONE: marker set. */
    public enum State {
        NONE_NEEDED,
        PENDING,
        DONE
    }

    private final File dataDir;
    private final File configFile;
    private final MigrationRunner runner;
    private MigrationRunner.Outcome outcome;
    private boolean titleShown;

    public MigrationGate(
            File dataDir,
            File configFile,
            List<MigrationStep> steps,
            MigrationRunner.SpaceProbe probe,
            Supplier<LocalDateTime> clock,
            Logger log) {
        this.dataDir = dataDir;
        this.configFile = configFile;
        this.runner = new MigrationRunner(dataDir, configFile, steps, probe, clock, log);
    }

    /** The probe that asks the file store of {@code where}. */
    public static MigrationRunner.SpaceProbe diskProbe() {
        return where -> Files.getFileStore(where).getUsableSpace();
    }

    /** Runs the unseen steps. Never throws. */
    public synchronized MigrationRunner.Outcome start() {
        try {
            outcome = runner.run();
        } catch (RuntimeException | LinkageError e) {
            outcome = new MigrationRunner.Outcome(MigrationRunner.Result.FAILED, 0, "unexpected: " + e);
        }
        return outcome;
    }

    /** The player-facing notice when the run was blocked or rolled back, else null. */
    public synchronized String notice() {
        if (outcome == null) return null;
        return switch (outcome.result()) {
            case NO_SPACE ->
                "DRT: not enough free disk space to back up your data before upgrading. Free "
                        + (outcome.neededBytes() >> 20) + " MB and restart. Nothing was changed.";
            case FAILED -> "DRT: the upgrade of your data failed and was undone. See the log. Your data is unchanged.";
            default -> null;
        };
    }

    public synchronized void onTitleScreen() {
        titleShown = true;
    }

    /** Writes the 3.2.0 marker when this launch qualifies. */
    public synchronized void onCleanStop() {
        if (!titleShown || outcome == null) return;
        MigrationRunner.Result r = outcome.result();
        if (r != MigrationRunner.Result.APPLIED && r != MigrationRunner.Result.UP_TO_DATE) return;
        UpgradeLog log = UpgradeLog.read(dataDir);
        if (log == null || log.isDone()) return;
        log.setDone(true);
        log.write(dataDir);
    }

    public State state() {
        return check(dataDir, configFile);
    }

    /** The state of a folder, for 3.2.1 to decide whether it may be opened. */
    public static State check(File dataDir, File configFile) {
        UpgradeLog log = UpgradeLog.read(dataDir);
        if (log != null) return log.isDone() ? State.DONE : State.PENDING;
        return hasData(dataDir, configFile) ? State.PENDING : State.NONE_NEEDED;
    }

    static boolean hasData(File dataDir, File configFile) {
        if (configFile.isFile()) return true;
        Path dir = dataDir.toPath();
        if (!Files.isDirectory(dir)) return false;
        try (var s = Files.list(dir)) {
            return s.anyMatch(p -> !p.getFileName().toString().equals(UpgradeLog.FILE));
        } catch (IOException e) {
            return true;
        }
    }
}
