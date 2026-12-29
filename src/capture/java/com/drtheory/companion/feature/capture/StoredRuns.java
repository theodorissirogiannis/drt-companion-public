package com.drtheory.companion.feature.capture;

import com.drtheory.companion.platform.run.RunLog;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** The {@link RunLog} over {@link RunStore}: the run index and the per-run rows other modules read. */
final class StoredRuns implements RunLog {

    @Override
    public List<Entry> runs() {
        List<Entry> out = new ArrayList<>();
        for (RunStore.Entry e : RunStore.load()) out.add(new Entry(e.id, e.startedAt()));
        return out;
    }

    @Override
    public List<JsonObject> dungeons(String runId) {
        return RunStore.dungeonsFor(runId);
    }

    @Override
    public List<DungeonEntry> dungeonHistory() {
        return RunStore.dungeonHistory();
    }

    @Override
    public List<JsonObject> kills(String runId) {
        return RunStore.killsFor(runId);
    }

    @Override
    public List<JsonObject> events(String runId, String event) {
        return RunStore.eventsFor(runId, event);
    }
}
