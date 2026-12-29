package com.drtheory.companion.platform.run;

import com.google.gson.JsonObject;
import java.util.List;

/**
 * The stored runs of the current wipe, read by the modules that show them (the Dungeon module's keys of past runs and its run-browser
 * views). Capture provides it: it owns the run files. The rows are the ones capture wrote ({@code dungeons.jsonl}, {@code kills.jsonl},
 * {@code events.jsonl}); a list is the same object until the store is reloaded, so a caller may keep what it built from it.
 */
public interface RunLog {

    /** One run of the index: its id and when it began (epoch ms, 0 when unknown). */
    record Entry(String id, long startedAt) {}

    /** The runs, newest first, the live one on top. Reads files: call it once and keep the result. */
    List<Entry> runs();

    /** The {@code dungeons.jsonl} rows of the run. */
    List<JsonObject> dungeons(String runId);

    /** A recorded dungeon row with the start of its enclosing activity run. */
    record DungeonEntry(long startedAt, JsonObject row) {}

    /** Current wipe's recorded dungeon history, newest first. */
    default List<DungeonEntry> dungeonHistory() {
        return runs().stream()
                .flatMap(run -> dungeons(run.id()).stream().map(row -> new DungeonEntry(run.startedAt(), row)))
                .toList();
    }

    /** The {@code kills.jsonl} rows of the run. */
    List<JsonObject> kills(String runId);

    /** The {@code events.jsonl} rows of the run whose {@code event} is {@code event}. */
    List<JsonObject> events(String runId, String event);
}
