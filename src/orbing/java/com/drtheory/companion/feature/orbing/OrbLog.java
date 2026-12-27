package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.drtheory.companion.core.io.RunLogEdits;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.ui.CleanUpTarget;
import com.drtheory.companion.ui.LogCleanUp;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
 *    "chance":0.021,"expected":47.6,"result":"Targets reached (Set 1)","metSet":1,"rolls":["§7#1 …", …]}
 * {@code snbt} (optional, row v2) is the item's stored tag at the run's end, for the Runs row's item tooltip.
 * {@code rolls} (optional, the run's last {@link #MAX_ROLLS} roll lines, oldest first) is absent from rows of older builds.
 * A Planner run also has {@code "mode":"planner"} (its {@code orb} is REFORGE so older builds still read it).
 * A Planner run also has {@code "plan":"CHEAPEST"|"CHANCE"} (optional): the mode whose policy ran, whose estimate {@code expected}
 * and {@code chance} (the plan's success share with the orbs held) describe.
 * Older builds also wrote one {"event":"roll"} line per orb; they are no longer written (D6) and are skipped on read.
 * The record parsing and formatting here are pure; only {@link #run}, {@link #load}, {@link #deleteRun}
 * and {@link #renameRun} touch the file.
 */
public final class OrbLog {

    public static final class Run {
        public long t;
        public String item = "", sets = "", result = "", name;
        /** The marked item's stored tag (as the shop rows keep it) when the run ended, or "": the Runs row shows its tooltip. */
        public String snbt = "";
        /** The lost item this row stands for (a chaos destroy or an unprotected failed scroll); null on a real run. Never written to orbing.jsonl. */
        public UpgradeAttempt loss;

        public OrbType orb = OrbType.REFORGE;
        /** A Planner run (row key {@code mode: "planner"}); its {@code orb} is the placeholder REFORGE, kept so older builds read the row. */
        public boolean planner;
        /** A planner run's plan mode ({@code CHEAPEST} / {@code CHANCE}, row key {@code plan}); "" on other rows and rows of older builds. */
        public String plan = "";

        public int used, min, metSet;
        /**
         * The run's roll lines, oldest first, as the side log shows them (colour codes and the ✓ on a row meeting a target; a
         * planner run's lines also name the orb or affix of the step); at most {@link OrbLog#MAX_ROLLS}, the last ones.
         */
        public List<String> rolls = new ArrayList<>();
        /** Chance per orb at the start (0..1) and the orbs expected from it (1/chance; -1 when the chance is 0). */
        public double chance, expected;

        /** The orb column of the tab: "Planner" for a planner run, else the orb's label. */
        public String orbLabel() {
            return planner ? "Planner" : orb.label;
        }

        /** A row built from an upgrade attempt that lost its item, not an orbing run. */
        public boolean isLoss() {
            return loss != null;
        }

        public boolean success() {
            return result != null && result.startsWith("Targets");
        }
    }

    // ------------------------------------------------------------------ pure parts

    /** The version of a row (key {@code v}, written first; a row without it is version 0). Versions 0 to 2 have the same rows; 2 added {@code snbt}. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 2, 0, 0, List.of(o -> o, o -> o));

    /** The most roll lines a run record keeps (the last ones), so the file stays small. */
    public static final int MAX_ROLLS = 500;

    /** The last {@link #MAX_ROLLS} of {@code lines}, as a new list. */
    public static List<String> capRolls(List<String> lines) {
        int from = Math.max(0, lines.size() - MAX_ROLLS);
        return new ArrayList<>(lines.subList(from, lines.size()));
    }

    static JsonObject toJson(Run r) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("event", "run");
        o.addProperty("t", r.t);
        o.addProperty("item", r.item);
        o.addProperty("orb", r.orb.name());
        if (r.planner) o.addProperty("mode", "planner");
        if (r.planner && !r.plan.isEmpty()) o.addProperty("plan", r.plan);
        o.addProperty("sets", r.sets);
        o.addProperty("used", r.used);
        o.addProperty("min", r.min);
        o.addProperty("chance", r.chance);
        o.addProperty("expected", r.expected);
        o.addProperty("result", Strip.strip(r.result));
        o.addProperty("metSet", r.metSet);
        if (r.name != null && !r.name.isBlank()) o.addProperty("name", r.name);
        if (!r.snbt.isEmpty()) o.addProperty("snbt", r.snbt);
        if (!r.rolls.isEmpty()) {
            JsonArray a = new JsonArray();
            for (String l : capRolls(r.rolls)) a.add(l);
            o.add("rolls", a);
        }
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
        r.planner = "planner".equals(str(o, "mode"));
        r.plan = str(o, "plan");
        r.sets = str(o, "sets");
        r.used = num(o, "used");
        r.min = num(o, "min");
        r.chance = o.has("chance") ? o.get("chance").getAsDouble() : 0;
        r.expected = o.has("expected") ? o.get("expected").getAsDouble() : -1;
        r.result = str(o, "result");
        r.metSet = num(o, "metSet");
        r.name = o.has("name") ? o.get("name").getAsString() : null;
        r.snbt = str(o, "snbt");
        if (o.has("rolls") && o.get("rolls").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("rolls")) if (e.isJsonPrimitive()) r.rolls.add(e.getAsString());
        r.rolls = capRolls(r.rolls);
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
