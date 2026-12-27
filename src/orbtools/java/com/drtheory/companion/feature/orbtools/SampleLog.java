package com.drtheory.companion.feature.orbtools;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.orbing.OrbToolsHook;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The sample file {@code orbtools/samples.jsonl}: one row per orb used in a sample run, appended only. Rows are written on a
 * background thread (the client thread only builds the row); the same thread keeps the per-kind totals the Sample page shows,
 * read from the file once on first use and then updated with every row.
 */
final class SampleLog {

    /** The file's name in the module's folder. */
    static final String FILE = "samples.jsonl";

    /** The row version. */
    static final int VERSION = 1;

    /** What the file holds for one kind, tier and rarity. */
    static final class Totals {
        private final Map<String, Integer> byOrb = new TreeMap<>();
        private final Map<String, Integer> altTypes = new TreeMap<>();
        private int altRows;

        private synchronized void add(String orb, Set<String> afterTypes) {
            byOrb.merge(orb, 1, Integer::sum);
            if (orb.equals("ALTERATION")) {
                altRows++;
                for (String t : afterTypes) altTypes.merge(t, 1, Integer::sum);
            }
        }

        /** Rows of {@code orb} logged. */
        synchronized int rows(String orb) {
            return byOrb.getOrDefault(orb, 0);
        }

        /** Alteration rows logged. */
        synchronized int alterationRows() {
            return altRows;
        }

        /** The bonus types seen after an Alteration with the number of rolls that had each, most first, at most {@code limit}. */
        synchronized List<Map.Entry<String, Integer>> topTypes(int limit) {
            List<Map.Entry<String, Integer>> all = new ArrayList<>(altTypes.entrySet());
            all.sort(
                    Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
            return List.copyOf(all.subList(0, Math.min(limit, all.size())).stream()
                    .map(e -> Map.entry(e.getKey(), e.getValue()))
                    .toList());
        }
    }

    private final Supplier<@Nullable File> file;
    private final ExecutorService pool;
    private final Map<String, Totals> totals = new ConcurrentHashMap<>();
    private volatile boolean loading;
    private boolean loadQueued;

    SampleLog(Supplier<@Nullable File> file, ExecutorService pool) {
        this.file = file;
        this.pool = pool;
    }

    /** The log of the game: the file in the data folder, a daemon thread. */
    static SampleLog live() {
        return new SampleLog(
                () -> {
                    File dir = DataDirs.of("orbtools");
                    return dir == null ? null : new File(dir, FILE);
                },
                Workers.register("drt-orbtools", "orbtools", Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "drt-orbtools");
                    t.setDaemon(true);
                    return t;
                })));
    }

    static String key(OrbToolsHook.Item i) {
        return i.kind() + "|T" + i.tier() + "|" + i.rarity();
    }

    /** The totals of one kind, tier and rarity (empty until the file is read). */
    Totals totals(OrbToolsHook.Item item) {
        ensureLoaded();
        return totals.getOrDefault(key(item), new Totals());
    }

    /** Whether the file is still being read. */
    boolean loading() {
        return loading;
    }

    private synchronized void ensureLoaded() {
        if (loadQueued) return;
        loadQueued = true;
        loading = true;
        pool.execute(() -> {
            try {
                File f = file.get();
                if (f != null && f.isFile()) Jsonl.each(f.toPath(), this::count);
            } finally {
                loading = false;
            }
        });
    }

    /** Appends the row off the client thread and counts it. */
    void record(OrbToolsHook.Sample s) {
        ensureLoaded();
        JsonObject row = toJson(s);
        pool.execute(() -> {
            File f = file.get();
            if (f != null) {
                Path p = f.toPath();
                Jsonl.append(p, row.toString());
            }
            add(s.item(), s.orb(), types(s.after()));
        });
    }

    /** Waits until everything queued so far is written (tests). */
    void flush() {
        try {
            pool.submit(() -> {}).get();
        } catch (Exception e) {
            Thread.currentThread().interrupt();
        }
    }

    private void count(String line) {
        try {
            JsonObject o = Jsonl.object(line);
            if (o == null || !o.has("orb") || !o.has("kind")) return;
            OrbToolsHook.Item item = new OrbToolsHook.Item(
                    o.get("kind").getAsString(),
                    o.has("tier") ? o.get("tier").getAsInt() : 0,
                    o.has("rarity") ? o.get("rarity").getAsString() : "",
                    0,
                    false,
                    0);
            Set<String> after = new HashSet<>();
            if (o.get("after") instanceof JsonArray a)
                for (JsonElement e : a)
                    if (e instanceof JsonObject eo && eo.has("type"))
                        after.add(eo.get("type").getAsString());
            add(item, o.get("orb").getAsString(), after);
        } catch (RuntimeException e) {
            // a damaged row is skipped
        }
    }

    private void add(OrbToolsHook.Item item, String orb, Set<String> afterTypes) {
        totals.computeIfAbsent(key(item), k -> new Totals()).add(orb, afterTypes);
    }

    private static Set<String> types(List<OrbToolsHook.Entry> entries) {
        Set<String> out = new HashSet<>();
        for (OrbToolsHook.Entry e : entries) out.add(e.type());
        return out;
    }

    static JsonObject toJson(OrbToolsHook.Sample s) {
        JsonObject o = new JsonObject();
        o.addProperty("v", VERSION);
        o.addProperty("t", s.t());
        o.addProperty("orb", s.orb());
        o.addProperty("kind", s.item().kind());
        o.addProperty("tier", s.item().tier());
        o.addProperty("rarity", s.item().rarity());
        o.addProperty("level", s.item().level());
        o.addProperty("mythic", s.item().mythic());
        o.addProperty("enchant", s.item().enchant());
        if (s.minPct() > 0) o.addProperty("min", s.minPct());
        o.addProperty("session", s.session());
        o.addProperty("n", s.n());
        o.add("before", entries(s.before()));
        o.add("after", entries(s.after()));
        return o;
    }

    private static JsonArray entries(List<OrbToolsHook.Entry> list) {
        JsonArray a = new JsonArray();
        for (OrbToolsHook.Entry e : list) {
            JsonObject o = new JsonObject();
            o.addProperty("type", e.type());
            if (!Double.isNaN(e.value())) o.addProperty("value", e.value());
            if (!Double.isNaN(e.lo())) o.addProperty("lo", e.lo());
            if (!Double.isNaN(e.hi())) o.addProperty("hi", e.hi());
            if (e.part() >= 0) o.addProperty("part", e.part());
            a.add(o);
        }
        return a;
    }
}
