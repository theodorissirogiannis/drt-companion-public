package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.io.Json;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The {@code conquest} object of a conquest run's summary: the conquest's name, where it was and the guild board with every player's points per
 * guild. {@code finalBoard} says whether the board is the one DR printed when the conquest ended (false: the last one seen before the player left).
 * Pure.
 */
public final class ConquestResult {

    private ConquestResult() {}

    /** {@code {"name":..,"near":..,"location":..,"guild":<your tag>,"finalBoard":true,"board":[{"rank":1,"guild":"<TAG>","guildName":..,"points":N,"players":[{"name":..,"points":N}]}]}}. */
    public static String toJson(
            String name, String near, String location, String myGuild, boolean finalBoard, List<Conquest.Entry> board) {
        StringBuilder rows = new StringBuilder("[");
        for (int i = 0; i < board.size(); i++) {
            Conquest.Entry e = board.get(i);
            StringBuilder players = new StringBuilder("[");
            for (int k = 0; k < e.players().size(); k++) {
                Conquest.Player p = e.players().get(k);
                if (k > 0) players.append(',');
                players.append(Json.obj().put("name", p.name()).put("points", p.points()));
            }
            if (i > 0) rows.append(',');
            rows.append(Json.obj()
                    .put("rank", e.rank())
                    .put("guild", e.guild())
                    .put("guildName", e.guildName())
                    .put("points", e.points())
                    .raw("players", players.append(']').toString()));
        }
        return Json.obj()
                .put("name", name)
                .put("near", near)
                .put("location", location)
                .put("guild", myGuild)
                .put("finalBoard", finalBoard)
                .raw("board", rows.append(']').toString())
                .toString();
    }

    /** The board of a run row's {@code conquest} field; empty for a run without one. */
    public static List<Conquest.Entry> board(JsonObject run) {
        List<Conquest.Entry> out = new ArrayList<>();
        JsonObject c = object(run, "conquest");
        if (c == null || !c.has("board") || !c.get("board").isJsonArray()) return out;
        for (JsonElement el : c.getAsJsonArray("board")) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            try {
                List<Conquest.Player> players = new ArrayList<>();
                if (o.has("players") && o.get("players").isJsonArray())
                    for (JsonElement pe : o.getAsJsonArray("players")) {
                        JsonObject p = pe.getAsJsonObject();
                        players.add(new Conquest.Player(
                                p.get("name").getAsString(), p.get("points").getAsLong()));
                    }
                out.add(new Conquest.Entry(
                        o.get("rank").getAsInt(),
                        o.get("guild").getAsString(),
                        o.get("points").getAsLong(),
                        players,
                        str(o, "guildName")));
            } catch (RuntimeException e) {
                // a malformed entry is skipped
            }
        }
        return out;
    }

    /** A string field of the run's {@code conquest} object ("name", "near", "guild"), or null. */
    public static String field(JsonObject run, String key) {
        JsonObject c = object(run, "conquest");
        return c == null ? null : str(c, key);
    }

    /** Whether the run's board is the final one (DR's list when the conquest ended). */
    public static boolean isFinal(JsonObject run) {
        JsonObject c = object(run, "conquest");
        return c != null && c.has("finalBoard") && c.get("finalBoard").getAsBoolean();
    }

    private static JsonObject object(JsonObject run, String key) {
        return run != null && run.has(key) && run.get(key).isJsonObject() ? run.getAsJsonObject(key) : null;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }
}
