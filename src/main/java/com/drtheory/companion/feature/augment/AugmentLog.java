package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpTarget;
import com.drtheory.companion.ui.LogCleanUp;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Augment history in drt-companion/augments.jsonl (kept across runs and sessions), read by the Augments tab:
 *   {"event":"roll","t":…,"item":"Crushing … Morning Star","type":"golden_shovel","tier":5,"rarity":"LEGENDARY",
 *    "mythic":false,"cost":150,"targets":{"dr:crushing":3},"must":["dr:crushing"],"rolled":{"dr:crushing":3,"dr:shatter":1},"hit":true}
 *   (a roll made with DR's own Augment button has {@code "manual":true}, empty targets and must, and the gems DR charged)
 *   {"event":"run","t":…,"item":…,"targets":{…},"must":[…],"rolls":30,"gems":4500,"result":"Targets reached"}
 */
public final class AugmentLog {

    public static final class Roll {
        public long t, cost;
        public String item, type;
        public int tier;
        public boolean mythic, hit, manual;
        /** Mandatory targets ("!"); older lines with "all":true count every target as mandatory. */
        public final List<String> must = new ArrayList<>();

        public final Map<String, Integer> targets = new LinkedHashMap<String, Integer>(),
                rolled = new LinkedHashMap<String, Integer>();
    }

    public static final class Run {
        public long t, gems;
        public int rolls;
        public String item, result, sets, name;
        public final List<String> must = new ArrayList<>();
        public final Map<String, Integer> targets = new LinkedHashMap<>();
    }

    /** The version of a row (key {@code v}, written first; a row without it is version 0). Version 0 to 1: a line with {@code "all":true} and no {@code must} lists every target as mandatory. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(AugmentLog::allMeansMust));

    private static JsonObject allMeansMust(JsonObject o) {
        if (!o.has("must")
                && o.has("all")
                && o.get("all").isJsonPrimitive()
                && o.get("all").getAsBoolean()) {
            JsonArray must = new JsonArray();
            if (o.has("targets") && o.get("targets").isJsonObject())
                for (String k : o.getAsJsonObject("targets").keySet()) must.add(k);
            o.add("must", must);
        }
        return o;
    }

    private static JsonObject row(String event) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("event", event);
        return o;
    }

    private static File file() {
        return new File(Session.baseDir(), "augments.jsonl");
    }

    private static JsonObject map(Map<String, Integer> m) {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, Integer> e : m.entrySet()) o.addProperty(e.getKey(), e.getValue());
        return o;
    }

    private static synchronized void append(JsonObject o) {
        if (Session.baseDir() == null) return;
        Jsonl.append(file().toPath(), o.toString());
    }

    private static JsonArray list(List<String> l) {
        JsonArray a = new JsonArray();
        for (String s : l) a.add(s);
        return a;
    }

    static void roll(
            String item,
            String type,
            int tier,
            boolean mythic,
            long cost,
            Map<String, Integer> targets,
            List<String> must,
            Map<String, Integer> rolled,
            boolean hit,
            boolean manual) {
        JsonObject o = row("roll");
        o.addProperty("t", System.currentTimeMillis());
        o.addProperty("item", item);
        o.addProperty("type", type);
        o.addProperty("tier", tier);
        o.addProperty("mythic", mythic);
        o.addProperty("cost", cost);
        o.add("targets", map(targets));
        o.add("must", list(must));
        o.add("rolled", map(rolled));
        o.addProperty("hit", hit);
        if (manual) o.addProperty("manual", true);
        append(o);
    }

    static void run(
            String item,
            Map<String, Integer> targets,
            List<String> must,
            int rolls,
            long gems,
            String result,
            String sets) {
        JsonObject o = row("run");
        o.addProperty("t", System.currentTimeMillis());
        o.addProperty("item", item);
        o.add("targets", map(targets));
        o.add("must", list(must));
        o.addProperty("rolls", rolls);
        o.addProperty("gems", gems);
        o.addProperty("result", Strip.strip(result));
        o.addProperty("sets", sets);
        append(o);
    }

    /**
     * The one thread the log's file work runs on when it comes from a screen: a load (the file is 20 MB after a few months) and the edits that
     * rewrite it all of it. One thread, so a load queued after an edit reads the edited file.
     */
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "drt-augment-log");
        t.setDaemon(true);
        return t;
    });

    /** {@link #load} off the calling thread: completes with the same {rolls, runs} (exceptionally if the file cannot be read). */
    public static CompletableFuture<Object[]> loadAsync() {
        return CompletableFuture.supplyAsync(AugmentLog::load, IO);
    }

    /**
     * {@link #loadAsync} for the Augments screen: {rolls, runs, liveRuns}. The first two are what the statistics count: the live rows, plus
     * every archived wipe's with {@code allWipes}; {@code liveRuns} are the live runs only (the list shows archived wipes as groups).
     */
    @SuppressWarnings("unchecked")
    public static CompletableFuture<Object[]> loadScopedAsync(boolean allWipes) {
        return CompletableFuture.supplyAsync(
                () -> {
                    Object[] live = load();
                    List<Roll> rolls = new ArrayList<>((List<Roll>) live[0]);
                    List<Run> runs = new ArrayList<>((List<Run>) live[1]);
                    if (allWipes)
                        for (ArchiveView.Group g : ArchiveView.groups(Session.baseDir(), Kind.AUGMENTS)) {
                            Object[] a = load(
                                    ArchiveView.file(Session.baseDir(), g.wipe().id(), Kind.AUGMENTS.file())
                                            .toPath());
                            rolls.addAll((List<Roll>) a[0]);
                            runs.addAll((List<Run>) a[1]);
                        }
                    return new Object[] {rolls, runs, live[1]};
                },
                IO);
    }

    /** {@link #deleteRun} off the calling thread; a {@link #loadAsync} started after this call sees the file without the run. */
    public static CompletableFuture<Void> deleteRunAsync(long t) {
        return CompletableFuture.runAsync(() -> deleteRun(t), IO);
    }

    /** {@link #renameRun} off the calling thread; a {@link #loadAsync} started after this call sees the new name. */
    public static CompletableFuture<Void> renameRunAsync(long t, String name) {
        return CompletableFuture.runAsync(() -> renameRun(t, name), IO);
    }

    /** Everything logged so far: {rolls, runs}. */
    public static Object[] load() {
        File f = Session.baseDir() == null ? null : file();
        return load(f == null ? null : f.toPath());
    }

    /** {rolls, runs} of one log file: the live one, or an archived wipe's (only read). */
    public static Object[] load(Path file) {
        List<Roll> rolls = new ArrayList<>();
        List<Run> runs = new ArrayList<>();
        if (file == null || !Files.isRegularFile(file)) return new Object[] {rolls, runs};
        for (JsonObject o : Jsonl.read(file, ROWS::current)) {
            String ev = o.has("event") ? o.get("event").getAsString() : "";
            if (ev.equals("roll")) {
                Roll r = new Roll();
                r.t = o.get("t").getAsLong();
                r.item = o.get("item").getAsString();
                r.type = o.has("type") ? o.get("type").getAsString() : "";
                r.tier = o.has("tier") ? o.get("tier").getAsInt() : 0;
                r.mythic = o.has("mythic") && o.get("mythic").getAsBoolean();
                r.cost = o.has("cost") ? o.get("cost").getAsLong() : 0;
                r.hit = o.has("hit") && o.get("hit").getAsBoolean();
                r.manual = o.has("manual") && o.get("manual").getAsBoolean();
                read(o, "targets", r.targets);
                read(o, "rolled", r.rolled);
                must(o, r.targets, r.must);
                rolls.add(r);
            } else if (ev.equals("run")) {
                Run r = new Run();
                r.t = o.get("t").getAsLong();
                r.item = o.get("item").getAsString();
                r.rolls = o.get("rolls").getAsInt();
                r.gems = o.get("gems").getAsLong();
                r.result = o.get("result").getAsString();
                r.sets = o.has("sets") ? o.get("sets").getAsString() : null;
                r.name = o.has("name") ? o.get("name").getAsString() : null;
                read(o, "targets", r.targets);
                must(o, r.targets, r.must);
                runs.add(r);
            }
        }
        return new Object[] {rolls, runs};
    }

    /**
     * The log's lines with the run logged at time {@code t} deleted ({@code rename == false}) or its custom name set
     * ({@code name} blank = back to the default). Rolls and other runs are kept as they are; a run is identified by its
     * timestamp (millisecond), so the first run with that time is changed.
     */
    public static List<String> editRun(List<String> lines, long t, boolean rename, String name) {
        List<String> out = new ArrayList<>(lines.size());
        boolean done = false;
        for (String line : lines) {
            if (done) {
                out.add(line);
                continue;
            }
            JsonObject o = Jsonl.object(line);
            if (o == null) {
                out.add(line);
                continue;
            }
            boolean hit = o.has("event")
                    && o.get("event").getAsString().equals("run")
                    && o.has("t")
                    && o.get("t").getAsLong() == t;
            if (!hit) {
                out.add(line);
                continue;
            }
            done = true;
            if (!rename) continue;
            if (name == null || name.isBlank()) o.remove("name");
            else o.addProperty("name", name.trim());
            out.add(o.toString());
        }
        return out;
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
        File f = Session.baseDir() == null ? null : file();
        if (f == null || !f.isFile()) return;
        Jsonl.rewrite(f, lines -> editRun(lines, t, rename, name));
    }

    private static void must(JsonObject o, Map<String, Integer> targets, List<String> into) {
        if (o.has("must") && o.get("must").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("must")) into.add(e.getAsString());
    }

    private static void read(JsonObject o, String key, Map<String, Integer> into) {
        if (!o.has(key) || !o.get(key).isJsonObject()) return;
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(key).entrySet())
            into.put(e.getKey(), e.getValue().getAsInt());
    }

    /** The Augments tab's clean-up: the rolls and runs of augments.jsonl by age, or all of them. */
    public static CleanUpTarget cleanUp() {
        return new LogCleanUp(
                "Clean up Augments",
                "rolls and runs",
                "Archived wipes and your odds settings are kept.",
                () -> Session.baseDir() == null ? List.of() : List.of(file()),
                () -> {});
    }

    private AugmentLog() {}
}
