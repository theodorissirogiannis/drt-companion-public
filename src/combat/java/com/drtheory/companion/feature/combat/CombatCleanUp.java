package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.CombatRecord;
import com.drtheory.companion.core.combat.CombatStore;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.ui.CleanUpTarget;
import java.io.File;
import java.util.List;

/**
 * The Combat tab's clean-up ({@link com.drtheory.companion.ui.CleanUpScreen}): the records of {@code combat.jsonl}, by age or all of them.
 * Records are rows of the file that grow while a fight runs, so they are counted as records (the latest row of each id), not as rows.
 */
public final class CombatCleanUp implements CleanUpTarget {

    private final Runnable after;

    /** {@code after} runs once records were deleted (the tab reads its list again). */
    public CombatCleanUp(Runnable after) {
        this.after = after;
    }

    private static List<CombatRecord> records() {
        File base = DataDirs.of(DataLayout.COMBAT);
        return base == null ? List.of() : CombatStore.load(base);
    }

    @Override
    public String title() {
        return "Clean up Combat (Beta)";
    }

    @Override
    public String noun() {
        return "combat records";
    }

    @Override
    public String keeps() {
        return CombatSettings.COMBAT_KEEP.get()
                ? "\"Keep combat records\" is on: nothing is deleted when you join."
                : "Records older than " + CombatStore.KEEP_DAYS + " days are deleted when you join (Settings, HUD).";
    }

    @Override
    public Summary summary() {
        File base = DataDirs.of(DataLayout.COMBAT);
        if (base == null) return new Summary(0, 0, 0);
        List<CombatRecord> all = CombatStore.load(base);
        long oldest =
                all.stream().mapToLong(r -> r.start).filter(t -> t > 0).min().orElse(0);
        return new Summary(CombatStore.sizeOnDisk(base), all.size(), oldest);
    }

    @Override
    public int deleteOlderThan(long cutoffMs) {
        File base = DataDirs.of(DataLayout.COMBAT);
        if (base == null) return 0;
        int before = records().size();
        CombatStore.prune(base, cutoffMs);
        CombatStore.await();
        after.run();
        return Math.max(0, before - records().size());
    }

    @Override
    public int deleteAll() {
        File base = DataDirs.of(DataLayout.COMBAT);
        if (base == null) return 0;
        int before = records().size();
        CombatStore.clear(base);
        CombatStore.await();
        after.run();
        return before;
    }
}
