package com.drtheory.companion.platform.run;

import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import java.util.List;

/**
 * The upgrade attempts of the current wipe ({@code upgrades.jsonl}). Capture provides it: it writes that file; the Orbing module's
 * upgrade pages read it here instead of the file.
 */
public interface UpgradeHistory {

    /** The attempts of the live wipe, oldest first as the file holds them; none before the data folder is known. Reads the file. */
    List<UpgradeAttempt> attempts();
}
