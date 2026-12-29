package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.JsonlPrune;
import com.drtheory.companion.core.text.ByteSize;
import com.drtheory.companion.ui.CleanUpTarget;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The Runs tab's clean-up ({@link com.drtheory.companion.ui.CleanUpScreen}): the finished runs of the current wipe (the live run and the
 * archived wipes stay), and the logs outside the runs as an extra button. Runs through {@link RunStore#delete}, so a deleted run is hidden
 * from the list and its folder is gone.
 */
public final class RunCleanUp implements CleanUpTarget {

    private final Runnable after;

    /** {@code after} runs once runs were deleted (the screen reloads its list). */
    public RunCleanUp(Runnable after) {
        this.after = after;
    }

    @Override
    public String title() {
        return "Clean up Runs";
    }

    @Override
    public String noun() {
        return "runs";
    }

    @Override
    public String keeps() {
        return "The run in progress and archived wipes are kept.";
    }

    private static List<RunStore.Entry> finished() {
        List<RunStore.Entry> out = new ArrayList<>();
        for (RunStore.Entry e : RunStore.load()) if (!e.live) out.add(e);
        return out;
    }

    @Override
    public Summary summary() {
        long bytes = 0, oldest = 0;
        List<RunStore.Entry> runs = finished();
        for (RunStore.Entry e : runs) {
            bytes += RunStore.sizeOf(RunStore.runDir(e.id));
            long t = e.startedAt();
            if (t > 0 && (oldest == 0 || t < oldest)) oldest = t;
        }
        return new Summary(bytes, runs.size(), oldest);
    }

    @Override
    public int deleteOlderThan(long cutoffMs) {
        int n = 0;
        for (RunStore.Entry e : finished()) {
            if (e.startedAt() <= 0 || e.startedAt() >= cutoffMs) continue;
            RunStore.delete(e.id);
            n++;
        }
        after.run();
        return n;
    }

    @Override
    public int deleteAll() {
        List<RunStore.Entry> runs = finished();
        for (RunStore.Entry e : runs) RunStore.delete(e.id);
        after.run();
        return runs.size();
    }

    @Override
    public List<Extra> extras() {
        return List.of(
                new Extra(
                        "Clean logs outside runs",
                        "Older days' logs and the shared logs from before per-run files",
                        () -> {
                            long freed = RunStore.cleanUp();
                            after.run();
                            return "Cleaned up " + ByteSize.human(freed) + " of logs outside runs";
                        }),
                new Extra(
                        "Empty the profile log",
                        "profile.jsonl: the Profile menu pages as they changed. The saved Item, Gem and Key Find stays.",
                        () -> {
                            File dir = DataDirs.of(DataLayout.CAPTURE);
                            int rows = dir == null ? 0 : JsonlPrune.removeAll(new File(dir, "profile.jsonl"));
                            return "Removed " + rows + " profile rows";
                        }));
    }
}
