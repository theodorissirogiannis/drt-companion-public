package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.Jsonl;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * One list that moves with a wipe: a JSON-lines file whose rows carry a time, the side files keyed by a row's id and the per-id
 * folders that belong to the rows. {@link #ALL} is the full set.
 *
 * @param file the log in the data folder (and in {@code archive/<wipe>/})
 * @param timeKey the number in a row that says when it happened (epoch ms); a row without one never moves
 * @param idKey the string in a row that names it for the side files and folders (null when nothing is keyed by it)
 * @param maps the map files keyed by that id
 * @param folder a folder of the data folder with one sub-folder per id (null for none)
 */
public record Kind(String file, String timeKey, String idKey, List<Side> maps, String folder) {

    /**
     * A map file ({@code {"<id>": value}}) whose entries move with the rows.
     *
     * @param onlyIfUnused moves an entry only when no row left behind has its id (an item seen in two wipes keeps its entry)
     * @param maxMerge on restore, the larger number wins when both sides have the id (otherwise the live entry stays)
     * @param pretty written indented like its owner does
     */
    public record Side(String file, boolean onlyIfUnused, boolean maxMerge, boolean pretty) {}

    public static final Kind RUNS = new Kind(
            "runs.jsonl",
            "startedAt",
            "runId",
            List.of(new Side("deleted_runs.json", false, false, true), new Side("run_names.json", false, false, true)),
            "runs");
    public static final Kind AUGMENTS = new Kind("augments.jsonl", "t", null, List.of(), null);
    public static final Kind SHOPS =
            new Kind("shops.jsonl", "t", "key", List.of(new Side("shops_seen.json", true, true, true)), null);
    public static final Kind ORBING = new Kind("orbing.jsonl", "t", null, List.of(), null);

    public static final Kind UPGRADES = new Kind("upgrades.jsonl", "t", "id", List.of(), null);

    public static final Kind TRADES = new Kind("shop_trades.jsonl", "t", null, List.of(), null);

    public static final List<Kind> ALL = List.of(RUNS, AUGMENTS, SHOPS, ORBING, TRADES, UPGRADES);

    /** The row's time, or -1 when the line is not an object or has none. */
    public long timeOf(String line) {
        JsonObject o = Jsonl.object(line);
        if (o == null) return -1;
        JsonElement t = o.get(timeKey);
        if (t == null || !t.isJsonPrimitive() || !t.getAsJsonPrimitive().isNumber()) return -1;
        return t.getAsLong();
    }

    /** The row's id, or null when the kind has none or the row lacks it. */
    public String idOf(String line) {
        if (idKey == null) return null;
        JsonObject o = Jsonl.object(line);
        if (o == null) return null;
        JsonElement t = o.get(idKey);
        return t != null && t.isJsonPrimitive() ? t.getAsString() : null;
    }
}
