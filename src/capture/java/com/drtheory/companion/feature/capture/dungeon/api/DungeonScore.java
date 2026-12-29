package com.drtheory.companion.feature.capture.dungeon.api;

import com.drtheory.companion.core.io.Json;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** One row of a dungeon's "Kill Score Leaderboard:" ({@code 2) <P>: 943}); the dungeon row keeps them all as {@code scores}. Pure. */
public record DungeonScore(int rank, String player, int score) {

    /** The rows as a JSON array text: {@code [{"rank":1,"player":"<P>","score":944},...]}. */
    public static String toJson(List<DungeonScore> scores) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < scores.size(); i++) {
            DungeonScore s = scores.get(i);
            if (i > 0) sb.append(',');
            sb.append(Json.obj().put("rank", s.rank).put("player", s.player).put("score", s.score));
        }
        return sb.append(']').toString();
    }

    /** The rows of a dungeon row's {@code scores} field; empty for a row from before it existed or one that is malformed. */
    public static List<DungeonScore> read(JsonObject dungeonRow) {
        List<DungeonScore> out = new ArrayList<>();
        if (dungeonRow == null
                || !dungeonRow.has("scores")
                || !dungeonRow.get("scores").isJsonArray()) return out;
        for (JsonElement el : dungeonRow.getAsJsonArray("scores")) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (!o.has("player") || !o.has("score") || !o.has("rank")) continue;
            try {
                out.add(new DungeonScore(
                        o.get("rank").getAsInt(),
                        o.get("player").getAsString(),
                        o.get("score").getAsInt()));
            } catch (RuntimeException e) {
                // a malformed entry is skipped
            }
        }
        return out;
    }
}
