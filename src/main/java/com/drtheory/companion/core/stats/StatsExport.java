package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;

/**
 * The file a player can save to send in their own counts ({@code statistics/export-<yyyy-MM-dd>[-test].json}): counts only. It holds the
 * schema version, the mod version, the period of the bundled base rates, the wipe start (a date), the shard ({@code main} or
 * {@code test}), the day of the export (a date) and one row per table row with trials: {@code table}, {@code fields} (the row's key
 * fields), {@code trials}, {@code hits}, {@code ifHits}, {@code weight}. It has no character key (an account digest), name, id, chat,
 * position or time of day. Nothing is uploaded; the player sends the file.
 */
public final class StatsExport {

    public static final Schema SCHEMA = Schema.of(1);

    private StatsExport() {}

    /** The file name of an export made on {@code day}. */
    public static String fileName(LocalDate day, boolean test) {
        return "export-" + day + (test ? "-test" : "") + ".json";
    }

    /** The export of one character's counts; {@code wipeStart} is a {@code yyyy-MM-dd} date or empty. */
    public static JsonObject build(
            StatsModel model, boolean test, String modVersion, BaseRates base, String wipeStart, LocalDate day) {
        JsonObject root = SCHEMA.header();
        root.addProperty("modVersion", modVersion);
        root.addProperty("baseFrom", base.from());
        root.addProperty("baseTo", base.to());
        root.addProperty("wipeStart", wipeStart);
        root.addProperty("shard", test ? "test" : "main");
        root.addProperty("day", day.toString());
        JsonArray rows = new JsonArray();
        Set<String> keys = new TreeSet<>(base.rows().keySet());
        keys.addAll(model.rows().keySet());
        for (String key : keys) {
            StatsModel.Counts n = StatsView.effective(model, key);
            if (n == null || n.trials() <= 0) continue;
            JsonObject j = new JsonObject();
            j.addProperty("table", StatsKey.table(key));
            JsonObject fields = new JsonObject();
            StatsKey.fields(key).forEach(fields::addProperty);
            j.add("fields", fields);
            j.addProperty("trials", n.trials());
            j.addProperty("hits", n.hits());
            j.addProperty("ifHits", n.ifHits());
            j.addProperty("weight", Math.round(n.weight() * 1000) / 1000.0);
            rows.add(j);
        }
        root.add("rows", rows);
        return root;
    }

    /** Writes the export into {@code dir} (replacing one of the same day); the file, or null when it could not be written. */
    public static File write(File dir, JsonObject export, LocalDate day, boolean test) {
        File out = new File(dir, fileName(day, test));
        return AtomicFiles.tryWrite(out, Gsons.PRETTY.toJson(export)) ? out : null;
    }
}
