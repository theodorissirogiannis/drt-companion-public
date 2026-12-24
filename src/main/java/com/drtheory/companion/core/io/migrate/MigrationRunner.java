package com.drtheory.companion.core.io.migrate;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Runs the migration steps a data folder has not seen: free-space check, a full backup, the unseen steps in order
 * (each recorded in {@code upgrade.json} once done), and a restore from the backup when one fails.
 */
public final class MigrationRunner {

    /** What a run did. */
    public enum Result {
        /** No data yet: nothing to migrate (the log is written as done). */
        NONE_NEEDED,
        /** Every step was already recorded. */
        UP_TO_DATE,
        /** The backup was made and the unseen steps ran. */
        APPLIED,
        /** Not enough free space: nothing was touched. */
        NO_SPACE,
        /** A step or the backup failed: the data is as before the run. */
        FAILED
    }

    public record Outcome(Result result, long neededBytes, String failedStep) {}

    /** Free bytes where the backup goes. */
    @FunctionalInterface
    public interface SpaceProbe {
        long freeBytes(Path where) throws IOException;
    }

    public static final String BACKUP_DIR = "drt-companion-backup";
    /** Spare room on top of the data size. */
    static final long MARGIN = 64L << 20;

    /** How many backup folders stay after a successful run. */
    static final int KEEP_BACKUPS = 2;

    private static final java.util.regex.Pattern BACKUP_NAME =
            java.util.regex.Pattern.compile("pre-3\\.2\\.0-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}(-\\d+)?");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final File dataDir;
    private final File configFile;
    private final List<MigrationStep> steps;
    private final SpaceProbe probe;
    private final Supplier<LocalDateTime> clock;
    private final Logger log;

    public MigrationRunner(
            File dataDir,
            File configFile,
            List<MigrationStep> steps,
            SpaceProbe probe,
            Supplier<LocalDateTime> clock,
            Logger log) {
        this.dataDir = dataDir;
        this.configFile = configFile;
        this.steps = steps;
        this.probe = probe;
        this.clock = clock;
        this.log = log;
    }

    public Outcome run() {
        UpgradeLog upgrade = UpgradeLog.read(dataDir);
        if (upgrade == null && !MigrationGate.hasData(dataDir, configFile)) {
            UpgradeLog fresh = new UpgradeLog();
            fresh.setDone(true);
            dataDir.mkdirs();
            fresh.write(dataDir);
            return new Outcome(Result.NONE_NEEDED, 0, "");
        }
        boolean first = upgrade == null;
        if (first) upgrade = new UpgradeLog();
        UpgradeLog current = upgrade;
        List<MigrationStep> unseen =
                steps.stream().filter(s -> !current.steps().containsKey(s.id())).toList();
        if (!first && unseen.isEmpty()) return new Outcome(Result.UP_TO_DATE, 0, "");

        Path root = dataDir.getAbsoluteFile().getParentFile().toPath().resolve(BACKUP_DIR);
        long needed;
        try {
            needed = Backup.sizeOf(dataDir.toPath()) + configFile.length() + MARGIN;
            if (probe.freeBytes(root.getParent()) < needed) {
                log.warn("Not enough disk space to back up the data before upgrading: {} bytes needed", needed);
                return new Outcome(Result.NO_SPACE, needed, "");
            }
        } catch (IOException e) {
            log.warn("Could not check the free disk space; not upgrading", e);
            return new Outcome(Result.FAILED, 0, "space check");
        }
        Path target = freeName(root);
        try {
            Backup.create(configFile, dataDir, target);
        } catch (IOException e) {
            log.warn("The backup failed; the data is unchanged", e);
            return new Outcome(Result.FAILED, 0, "backup");
        }
        UpgradeLog before = current.copy();
        before.setBackup(target.toString());
        current.setBackup(target.toString());
        current.setDone(false);
        if (!current.write(dataDir)) return new Outcome(Result.FAILED, 0, "log");
        MigrationStep.Context ctx = new MigrationStep.Context(dataDir, configFile, log);
        for (MigrationStep step : unseen) {
            try {
                log.info("Upgrading: {} ({})", step.id(), step.description());
                step.apply(ctx);
                current.steps().put(step.id(), clock.get().toString());
                if (!current.write(dataDir)) throw new IOException("upgrade.json could not be written");
            } catch (Exception | LinkageError e) {
                log.error("Upgrade step {} failed; restoring the data from {}", step.id(), target, e);
                restoreAfterFailure(target, before);
                return new Outcome(Result.FAILED, 0, step.id());
            }
        }
        prune(root, target);
        return new Outcome(Result.APPLIED, needed, "");
    }

    /**
     * After a successful run: keeps the {@link #KEEP_BACKUPS} newest backup folders this runner made (name
     * {@code pre-3.2.0-<stamp>[-n]}, newest by name) and deletes the older ones. The backup just made is never deleted, and
     * nothing that does not match the name is touched.
     */
    private void prune(Path root, Path justMade) {
        File[] kids = root.toFile()
                .listFiles(
                        f -> f.isDirectory() && BACKUP_NAME.matcher(f.getName()).matches());
        if (kids == null || kids.length <= KEEP_BACKUPS) return;
        List<File> sorted = new java.util.ArrayList<>(List.of(kids));
        sorted.sort(java.util.Comparator.comparing(File::getName)
                .thenComparingLong(File::lastModified)
                .reversed());
        for (File old : sorted.subList(KEEP_BACKUPS, sorted.size())) {
            if (old.toPath().equals(justMade)) continue;
            try {
                Backup.deleteTree(old.toPath());
                log.info("Removed the old upgrade backup {}", old);
            } catch (IOException e) {
                log.warn("Could not remove the old upgrade backup {}", old, e);
            }
        }
    }

    private void restoreAfterFailure(Path backup, UpgradeLog before) {
        try {
            Backup.restore(configFile, dataDir, backup);
        } catch (IOException | RuntimeException e) {
            log.error("Restoring from {} failed; copy it back by hand", backup, e);
        }
        before.setDone(false);
        before.write(dataDir);
    }

    private Path freeName(Path root) {
        String base = "pre-3.2.0-" + clock.get().format(STAMP);
        Path p = root.resolve(base);
        for (int i = 2; Files.exists(p); i++) p = root.resolve(base + "-" + i);
        return p;
    }
}
