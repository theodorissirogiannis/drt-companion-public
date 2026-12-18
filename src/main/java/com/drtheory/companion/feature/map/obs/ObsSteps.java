package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.io.FolderVersions;
import java.io.File;
import java.util.Map;

/**
 * The one-off fixes of the observation data, recorded as numbered steps in {@code migrations.json} ({@link FolderVersions}): the three that
 * leave a {@code .done} marker (the markers stay and are still written, because an older jar checks only them) and the two that the code
 * applies on every load ({@code ChestSet.settleByState}, {@code RegionDev.applyRenames}). A world's steps are in its own folder, the
 * vault-key replay's in {@code map/observations/} (it covers every world).
 */
final class ObsSteps {

    /** {@code RegionRows.purge}: the instance rows leaked into {@code regions.jsonl}; 2 is the rule of {@code regions-purged-2.done}. */
    static final String REGIONS_PURGE = "regions-purge";

    static final int REGIONS_PURGE_N = 2;

    /** {@code HotZoneCleanup}: {@code hotzone_cleanup.done} in the world folder of Andalucia. */
    static final String HOT_ZONE_CLEANUP = "hot-zone-cleanup";

    /** {@code VaultKeyReplay}: {@code vault_keys.replay.done} in {@code map/observations/}. */
    static final String VAULT_KEY_REPLAY = "vault-key-replay";

    /** {@code ChestSet.settleByState}: an untyped spawner in a live state is a plain one, applied when {@code chests.json} is read. */
    static final String CHEST_SETTLE_BY_STATE = "chest-settle-by-state";

    /** {@code RegionDev.applyRenames}: the retired and moved region names, applied when a world's development view is opened. */
    static final String REGION_RENAMES = "region-renames";

    /** Records that {@code step} (number {@code n}) has run for the data in {@code folder}. */
    static void done(File folder, String step, int n) {
        if (folder != null) FolderVersions.stampSteps(folder, Map.of(step, n));
    }

    /** Records step number 1. */
    static void done(File folder, String step) {
        done(folder, step, 1);
    }

    private ObsSteps() {}
}
