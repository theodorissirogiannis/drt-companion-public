package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.drtheory.companion.core.io.RunLogEdits;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.ui.CleanUpTarget;
import com.drtheory.companion.ui.LogCleanUp;
import com.google.gson.JsonObject;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Orbing history in drt-companion/orbing.jsonl (kept across runs and sessions), read by the Orbing tab:
 *   {"event":"run","t":…,"item":…,"orb":"REFORGE","sets":"Set 1: !HP ≥85% + ARMOR Low ≥70%","used":42,"min":30,
 *    "chance":0.021,"expected":47.6,"result":"Targets reached (Set 1)","metSet":1}
 * Older builds also wrote one {"event":"roll"} line per orb; they are no longer written (D6) and are skipped on read.
 * The record parsing and formatting here are pure; only {@link #run}, {@link #load}, {@link #deleteRun}
 * and {@link #renameRun} touch the file.
 */
public final class OrbLog {

    public static final class Run {
        public long t;
        public String item = "", sets = "", result = "", name;
        public OrbType orb = OrbType.REFORGE;
        public int used, min, metSet;
        /** Chance per orb at the start (0..1) and the orbs expected from it (1/chance; -1 when the chance is 0). */
        public double chance, expected;

        public boolean success() {
            return result != null && result.startsWith("Targets");
        }
    }

    // ------------------------------------------------------------------ pure parts

    /** The version of a row (key {@code v}, written first; a row without it is version 0). Version 0 and 1 have the same rows. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(o -> o));

    static JsonObject toJson(Run r) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("event", "run");
        o.addProperty("t", r.t);
        o.addProperty("item", r.item);
        o.addProperty("orb", r.orb.name());
        o.addProperty("sets", r.sets);
        o.addProperty("used", r.used);
        o.addProperty("min", r.min);
        o.addProperty("chance", r.chance);
        o.addProperty("expected", r.expected);
        o.addProperty("result", Strip.strip(r.result));
        o.addProperty("metSet", r.metSet);
        if (r.name != null && !r.name.isBlank()) o.addProperty("name", r.name);
        return o;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static int num(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : 0;
    }

    private static OrbType orb(JsonObject o) {
        try {
            return OrbType.valueOf(str(o, "orb"));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static Run runFrom(JsonObject o) {
        OrbType orb = orb(o);
        if (orb == null || !o.has("t")) return null;
        Run r = new Run();
        r.t = o.get("t").getAsLong();
        r.item = str(o, "item");
        r.orb = orb;
        r.sets = str(o, "sets");
        r.used = num(o, "used");
        r.min = num(o, "min");
        r.chance = o.has("chance") ? o.get("chance").getAsDouble() : 0;
        r.expected = o.has("expected") ? o.get("expected").getAsDouble() : -1;
        r.result = str(o, "result");
        r.metSet = num(o, "metSet");
        r.name = o.has("name") ? o.get("name").getAsString() : null;
        return r;
    }

    /** The runs of the log's lines, in file order; per-orb "roll" lines of older builds and lines that are not valid records are skipped. */
    public static List<Run> parse(Iterable<String> lines) {
        return Jsonl.parse(lines, o -> {
            JsonObject row = ROWS.current(o);
            return str(row, "event").equals("run") ? runFrom(row) : null;
        });
    }

    /**
     * "Set 1: !HP ≥85% + ARMOR Low ≥70% | Set 2: …" (like the Augment log's sets, with the target %): {@code !} marks a
     * mandatory row, {@code labels} maps row keys to row labels. Sets without targets are left out.
     */
    public static String describeSets(
            List<Map<String, Double>> sets, List<Set<String>> must, Map<String, String> labels) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < sets.size(); i++) {
            if (sets.get(i).isEmpty()) continue;
            if (b.length() > 0) b.append(" | ");
            b.append("Set ").append(i + 1).append(": ");
            boolean first = true;
            for (Map.Entry<String, Double> e : sets.get(i).entrySet()) {
                if (!first) b.append(" + ");
                first = false;
                b.append(must.get(i).contains(e.getKey()) ? "!" : "")
                        .append(labels.getOrDefault(e.getKey(), e.getKey()))
                        .append(" ≥")
                        .append(Math.round(e.getValue() * 100))
                        .append('%');
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ file

    private static File file() {
        return new File(DataDirs.of(DataLayout.ORBING), "orbing.jsonl");
    }

    private static synchronized void append(JsonObject o) {
        if (DataDirs.of(DataLayout.ORBING) == null) return;
        Jsonl.append(file().toPath(), o.toString());
    }

    /** Logs a finished run (the caller checks that at least one orb was used). */
    public static void run(Run r) {
        r.t = System.currentTimeMillis();
        append(toJson(r));
    }

    /** Every run logged so far. */
    public static List<Run> load() {
        File f = DataDirs.of(DataLayout.ORBING) == null ? null : file();
        if (f == null || !f.isFile()) return new ArrayList<>();
        return parse(Jsonl.lines(f.toPath()));
    }

    /** The runs of an archived wipe's {@code orbing.jsonl} (it is only read). */
    public static List<Run> load(Path archiveFile) {
        return parse(Jsonl.lines(archiveFile));
    }

    /** Deletes the run logged at {@code t} from the log file. */
    public static synchronized void deleteRun(long t) {
        rewrite(t, false, null);
    }

    /** Gives the run logged at {@code t} a custom name (blank clears it). */
    public static synchronized void renameRun(long t, String name) {
        rewrite(t, true, name);
    }

    private static void rewrite(long t, boolean rename, String name) {
        File f = DataDirs.of(DataLayout.ORBING) == null ? null : file();
        if (f == null || !f.isFile()) return;
        Jsonl.rewrite(f, lines -> RunLogEdits.editRun(lines, t, rename, name));
    }

    /** The Orbing tab's clean-up: the runs of orbing.jsonl by age, or all of them. */
    public static CleanUpTarget cleanUp() {
        return new LogCleanUp(
                "Clean up Orbing",
                "runs",
                "Archived wipes and your orb settings are kept.",
                () -> DataDirs.of(DataLayout.ORBING) == null ? List.of() : List.of(file()),
                () -> {});
    }

    private OrbLog() {}
}
