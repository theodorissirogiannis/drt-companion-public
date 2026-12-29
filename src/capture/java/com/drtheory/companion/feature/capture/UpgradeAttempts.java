package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.domain.upgrade.UpgradeLog;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.platform.run.UpgradeHistory;
import java.io.File;
import java.util.List;

/** The {@link UpgradeHistory} over {@code capture/upgrades.jsonl}, the file {@link UpgradeTracker} appends to. */
final class UpgradeAttempts implements UpgradeHistory {

    @Override
    public List<UpgradeAttempt> attempts() {
        File dir = DataDirs.of(DataLayout.CAPTURE);
        return dir == null ? List.of() : UpgradeLog.load(new File(dir, "upgrades.jsonl").toPath());
    }
}
