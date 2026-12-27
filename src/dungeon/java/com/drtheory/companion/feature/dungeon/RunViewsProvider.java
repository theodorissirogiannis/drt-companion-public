package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.feature.capture.RunStore;
import com.drtheory.companion.feature.capture.RunViews;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Dungeon module's {@link RunViews}: the dungeon and conquest views for the run browser. The browser asks every frame, so the
 * lines of a run are kept until the run store hands out new rows (it does after a reload).
 */
final class RunViewsProvider implements RunViews {

    private record Cached(List<JsonObject> dungeons, List<String> lines) {}

    private final Map<String, Cached> cache = new HashMap<>();

    @Override
    public List<String> lines(RunStore.Entry run) {
        List<JsonObject> dungeons = RunStore.dungeonsFor(run.id);
        Cached c = cache.get(run.id);
        if (c != null && c.dungeons() == dungeons) return c.lines();
        List<String> out = new ArrayList<>(ConquestRunView.lines(run.row));
        if (!dungeons.isEmpty()) {
            if (!out.isEmpty()) out.add("");
            out.addAll(DungeonRunView.lines(
                    dungeons,
                    RunStore.killsFor(run.id),
                    RunStore.eventsFor(run.id, "chat_event"),
                    WikiModifiers::forTier));
        }
        cache.put(run.id, new Cached(dungeons, out));
        return out;
    }
}
