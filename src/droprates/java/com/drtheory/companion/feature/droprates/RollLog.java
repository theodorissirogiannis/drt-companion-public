package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.Workers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The run's files: {@code droprates/rolls.jsonl} gets one row per counted redraw and one per skipped one (appended on a background
 * thread; the client thread only builds the row), and {@code droprates/summary.json} (counts per tier, summed over the runs) is
 * rewritten when a run ends. A row holds the page, the level, the tier, the method and the item rarities: no player and no item names.
 */
final class RollLog implements Sampler.Sink {

    static final String ROLLS = "rolls.jsonl";
    static final String SUMMARY = "summary.json";
    static final int VERSION = 2;

    private final Supplier<@Nullable File> folder;
    private final ExecutorService pool;
    private final Consumer<String> chat;

    RollLog(Supplier<@Nullable File> folder, ExecutorService pool, Consumer<String> chat) {
        this.folder = folder;
        this.pool = pool;
        this.chat = chat;
    }

    /** The log of the game: the {@code droprates} data folder, a daemon thread, a line in the chat at the end. */
    static RollLog live(Consumer<String> chat) {
        return new RollLog(
                () -> DataDirs.of("droprates"),
                Workers.register("drt-droprates", "droprates", Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "drt-droprates");
                    t.setDaemon(true);
                    return t;
                })),
                chat);
    }

    @Override
    public void counted(long t, Page page, String method, List<String> rarities, List<String> dupes) {
        append(rollRow(t, page, method, rarities, dupes));
    }

    @Override
    public void skipped(long t, String reason, @Nullable Page page) {
        append(skipRow(t, reason, page));
    }

    @Override
    public void finished(Sampler.Stats stats, String reason) {
        chat.accept(line(stats, reason));
        if (stats.counted() == 0) return;
        pool.execute(() -> {
            File dir = folder.get();
            if (dir == null) return;
            File f = new File(dir, SUMMARY);
            String old = AtomicFiles.readText(f);
            JsonObject existing = null;
            try {
                if (old != null && JsonParser.parseString(old) instanceof JsonObject o) existing = o;
            } catch (RuntimeException e) {
                // an unreadable summary is started again; rolls.jsonl keeps every row
            }
            AtomicFiles.tryWrite(f, Gsons.PRETTY.toJson(merge(existing, stats)) + "\n");
        });
    }

    private void append(JsonObject row) {
        pool.execute(() -> {
            File dir = folder.get();
            if (dir != null) Jsonl.append(new File(dir, ROLLS).toPath(), row.toString());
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

    /** The chat line at the end of a run: the reason and the totals. */
    static String line(Sampler.Stats s, String reason) {
        StringBuilder b = new StringBuilder("§7Drop rates stopped (" + reason + "): ");
        b.append(s.counted()).append(" redraws, ").append(s.items()).append(" items");
        if (s.counted() > 0) {
            for (Map.Entry<String, Integer> e : s.counts().entrySet())
                b.append(", ")
                        .append(e.getKey().toLowerCase(java.util.Locale.ROOT))
                        .append(' ')
                        .append(e.getValue());
        }
        if (s.skipped() > 0) b.append(", ").append(s.skipped()).append(" skipped");
        return b.toString();
    }

    /** A counted redraw: the page, the rarities and the items' dupe ids in slot order (no other item data is kept). */
    static JsonObject rollRow(long t, Page page, String method, List<String> rarities, List<String> dupes) {
        JsonObject o = base(t);
        o.addProperty("page", page.name());
        o.addProperty("level", page.level());
        o.addProperty("tier", page.tier());
        o.addProperty("method", method);
        JsonArray a = new JsonArray();
        for (String r : rarities) a.add(r);
        o.add("rarities", a);
        JsonArray d = new JsonArray();
        for (String id : dupes) d.add(id);
        o.add("dupes", d);
        return o;
    }

    static JsonObject skipRow(long t, String reason, @Nullable Page page) {
        JsonObject o = base(t);
        o.addProperty("skip", reason);
        if (page != null) {
            o.addProperty("page", page.name());
            o.addProperty("level", page.level());
            o.addProperty("tier", page.tier());
            o.addProperty("rarity", page.rarity());
        }
        return o;
    }

    private static JsonObject base(long t) {
        JsonObject o = new JsonObject();
        o.addProperty("version", VERSION);
        o.addProperty("t", t);
        return o;
    }

    /**
     * The summary after a run: {@code existing} (or nothing) with the run's counts added to its page and tier, {@code
     * {version, pages: {"Weapons": {"1": {counts, items, redraws, legendaries, first, last}}}}}. A version 1 file's
     * {@code tiers} (Weapons only) is kept as it is.
     */
    static JsonObject merge(@Nullable JsonObject existing, Sampler.Stats s) {
        JsonObject root = existing != null ? existing : new JsonObject();
        root.addProperty("version", VERSION);
        JsonObject pages = child(root, "pages");
        JsonObject tiers = child(pages, s.page());
        String key = Integer.toString(s.tier());
        JsonObject tier =
                tiers.has(key) && tiers.get(key).isJsonObject() ? tiers.getAsJsonObject(key) : new JsonObject();
        tiers.add(key, tier);
        JsonObject counts = tier.has("counts") && tier.get("counts").isJsonObject()
                ? tier.getAsJsonObject("counts")
                : new JsonObject();
        for (Map.Entry<String, Integer> e : s.counts().entrySet()) {
            int before = counts.has(e.getKey()) ? counts.get(e.getKey()).getAsInt() : 0;
            counts.addProperty(e.getKey(), before + e.getValue());
        }
        tier.add("counts", counts);
        tier.addProperty("items", get(tier, "items") + s.items());
        tier.addProperty("redraws", get(tier, "redraws") + s.counted());
        tier.addProperty("legendaries", get(tier, "legendaries") + s.legendaries());
        long first = tier.has("first") ? tier.get("first").getAsLong() : s.first();
        tier.addProperty("first", Math.min(first, s.first()));
        long last = tier.has("last") ? tier.get("last").getAsLong() : s.last();
        tier.addProperty("last", Math.max(last, s.last()));
        return root;
    }

    private static JsonObject child(JsonObject parent, String key) {
        JsonObject o =
                parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
        parent.add(key, o);
        return o;
    }

    private static int get(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsInt() : 0;
    }
}
