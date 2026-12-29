package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.domain.dungeon.DungeonModifiers;
import com.drtheory.companion.platform.hudtext.RunViews;
import com.drtheory.companion.platform.run.RunLog;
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
    private final ServiceRef<RunLog> log;

    RunViewsProvider(ServiceRef<RunLog> log) {
        this.log = log;
    }

    @Override
    public List<String> lines(RunViews.Run run) {
        RunLog runLog = log.find();
        List<JsonObject> dungeons = runLog == null ? List.of() : runLog.dungeons(run.id());
        Cached c = cache.get(run.id());
        if (c != null && c.dungeons() == dungeons) return c.lines();
        List<String> out = new ArrayList<>(ConquestRunView.lines(run.row()));
        if (runLog != null && !dungeons.isEmpty()) {
            if (!out.isEmpty()) out.add("");
            out.addAll(DungeonRunView.lines(
                    dungeons,
                    runLog.kills(run.id()),
                    runLog.events(run.id(), "chat_event"),
                    DungeonModifiers::forTier));
        }
        cache.put(run.id(), new Cached(dungeons, out));
        return out;
    }
}
