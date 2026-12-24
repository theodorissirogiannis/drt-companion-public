package com.drtheory.companion.core.io.migrate;

import java.io.File;
import org.slf4j.Logger;

/**
 * One one-time change to the player's config or data folder, run by {@link MigrationRunner} on the first launch that
 * has not seen it. A step must be idempotent: running it on data it already changed leaves the data as it is.
 */
public interface MigrationStep {

    /** What a step may touch: the data folder, the config file and a logger. */
    record Context(File dataDir, File configFile, Logger log) {}

    /** {@code drtcompanion:<module>/<step>}. */
    String id();

    /** One line for the log and the notice. */
    String description();

    /** Applies the step; any exception means the run is rolled back from the backup. */
    void apply(Context ctx) throws Exception;
}
