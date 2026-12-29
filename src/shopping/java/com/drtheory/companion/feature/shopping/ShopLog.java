package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.feature.shopping.prices.api.Prices;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.SharedPrices;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The shop price history on disk. {@code shops.jsonl} holds only rows that carry news (new item, new price / count / slot);
 * the last-seen time of items that were looked at again unchanged goes into {@code shops_seen.json}, one small key -> time map rewritten once
 * per shop visit, so re-opening a shop never grows the log. {@link #parse} / {@link #parseSeen} are pure (tested).
 */
public final class ShopLog {

    /** A visit shorter than this is not scanned: the stock may not have arrived whole. */
    static final long MIN_VISIT_MS = 400;

    private static volatile ShopHistory history;
    private static Thread loader;

    // ------------------------------------------------------------------ pure parts

    public static List<ShopRow> parse(Iterable<String> lines) {
        return Jsonl.parse(lines, o -> ShopRow.fromJson(ShopRow.ROWS.current(o)));
    }

    public static Map<String, Long> parseSeen(String json) {
        try {
            return parseSeenStrict(json);
        } catch (RuntimeException err) {
            Failures.skipped("ShopLog.parseSeen", err);
            return new HashMap<>(); // unreadable: nothing extra is known
        }
    }

    /** Like {@link #parseSeen}, but a text that is not a map of times throws. */
    static Map<String, Long> parseSeenStrict(String json) {
        Map<String, Long> m = new HashMap<>();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet())
            m.put(e.getKey(), e.getValue().getAsLong());
        return m;
    }

    public static String seenJson(Map<String, Long> m) {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, Long> e : m.entrySet()) o.addProperty(e.getKey(), e.getValue());
        return Gsons.PRETTY.toJson(o);
    }

    // ------------------------------------------------------------------ file

    private static File file(String name) {
        return new File(DataDirs.of(DataLayout.SHOPPING), name);
    }

    /** A file of the live shop data (null while there is no data folder). */
    static File fileOrNull(String name) {
        return DataDirs.of(DataLayout.SHOPPING) == null ? null : file(name);
    }

    /** Reads the files on a background thread (call once at client start); {@link #history()} is null until it is done. */
    public static synchronized void preload() {
        if (history != null || loader != null) return;
        loader = new Thread(
                () -> {
                    ShopHistory h = load();
                    synchronized (ShopLog.class) {
                        if (history == null) history = h;
                    }
                    Prices.publish();
                },
                "drt-shop-log");
        loader.setDaemon(true);
        loader.start();
    }

    /** Forgets the loaded history and reads the files again on a background thread (the files changed under it, e.g. a wipe was archived). */
    public static synchronized void reload() {
        history = null;
        loader = null;
        Prices.forget();
        preload();
    }

    /** The loaded history, or null while it is still being read (the render thread never waits for the file). */
    public static ShopHistory history() {
        return history;
    }

    /** The history, waiting for the loader (or reading the files here) when it is not there yet: for the close listener, never for drawing. */
    private static ShopHistory historyBlocking() {
        Thread t;
        synchronized (ShopLog.class) {
            if (history != null) return history;
            t = loader;
        }
        if (t != null) {
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        synchronized (ShopLog.class) {
            if (history == null) {
                history = load();
                Prices.publish();
            }
            return history;
        }
    }

    private static ShopHistory load() {
        if (DataDirs.of(DataLayout.SHOPPING) == null) return new ShopHistory();
        List<ShopRow> rows = parse(Jsonl.lines(file("shops.jsonl").toPath()));
        // an unreadable shops_seen.json is kept as .bad-<epoch>
        Map<String, Long> seen = AtomicFiles.load(file("shops_seen.json"), ShopLog::parseSeenStrict, HashMap::new);
        ShopHistory h = ShopHistory.build(rows, seen);
        h.setIgnored(ShopIgnoreStore.read(file("shops_ignored.json")));
        return h;
    }

    /** The history of an archived wipe, read from {@code archive/<wipe>/} and never written. */
    public static ShopHistory loadArchived(File dir, String wipeId) {
        return ShopHistory.build(archivedRows(dir, wipeId), archivedSeen(dir, wipeId));
    }

    private static List<ShopRow> archivedRows(File dir, String wipeId) {
        return parse(
                Jsonl.lines(ArchiveView.file(dir, wipeId, Kind.SHOPS.file()).toPath()));
    }

    private static Map<String, Long> archivedSeen(File dir, String wipeId) {
        File f = ArchiveView.file(dir, wipeId, "shops_seen.json");
        try {
            return f.isFile() ? parseSeenStrict(Files.readString(f.toPath())) : new HashMap<>();
        } catch (IOException | RuntimeException e) {
            return new HashMap<>(); // read-only: an unreadable archive file is left as it is
        }
    }

    /** The history of every wipe together: the archived rows and the live ones (the "All wipes" statistics). Read-only. */
    public static ShopHistory loadAll(File dir, ShopHistory live) {
        List<ShopRow> rows = new ArrayList<>();
        Map<String, Long> seen = new HashMap<>(live.seenIndex());
        for (ArchiveView.Group g : ArchiveView.groups(dir, Kind.SHOPS)) {
            rows.addAll(archivedRows(dir, g.wipe().id()));
            archivedSeen(dir, g.wipe().id()).forEach((k, v) -> seen.merge(k, v, Math::max));
        }
        for (ShopHistory.Entry e : live.entries().values()) rows.addAll(e.rows);
        rows.sort(java.util.Comparator.comparingLong(ShopRow::t));
        ShopHistory all = ShopHistory.build(rows, seen);
        all.setIgnored(live.ignored());
        return all;
    }

    /**
     * Shop close listener: scans the last stock of the visit into the history. Client thread only, and deliberately not
     * {@code synchronized}: {@link #historyBlocking()} may join the loader, which needs the class lock to publish, so
     * holding it here would deadlock a shop closed while the history is still loading.
     */
    public static void onClose(ShopVisit v) {
        if (v == null
                || v.owner() == null
                || v.stock().isEmpty()
                || DataDirs.of(DataLayout.SHOPPING) == null
                || !ShoppingModule.enabled()) return;
        long now = System.currentTimeMillis();
        if (now - v.time() < MIN_VISIT_MS) return;
        List<ShopHistory.Observed> obs = new ArrayList<>();
        for (ShopScreen.Stock s : v.stock())
            obs.add(new ShopHistory.Observed(s.slot(), s.item(), () -> ItemSnbt.encode(s.stack())));
        ShopHistory.Result r = historyBlocking().scan(now, v.owner(), obs);
        if (!r.rows().isEmpty()) append(r.rows());
        Prices.seen(SharedPrices.book(), historyBlocking(), r.seenKeys(), now);
        writeSeen();
    }

    private static void append(List<ShopRow> rows) {
        Jsonl.append(
                file("shops.jsonl").toPath(),
                rows.stream().map(r -> r.toJson().toString()).toList());
    }

    private static void writeSeen() {
        AtomicFiles.tryWrite(file("shops_seen.json"), seenJson(historyBlocking().seenIndex()));
    }

    /** Ignores or un-ignores an item (by its history key) and saves the list. Existing rows stay. Client thread only; not synchronized, see {@link #onClose}. */
    public static void ignore(String key, boolean on) {
        ShopHistory h = historyBlocking();
        h.ignore(key, on);
        if (DataDirs.of(DataLayout.SHOPPING) != null) ShopIgnoreStore.write(file("shops_ignored.json"), h.ignored());
        Prices.publish();
    }

    /** Removes an item's rows from the log (Delete in the Shops tab). Client thread only; not synchronized, see {@link #onClose}. */
    public static void delete(String key) {
        historyBlocking().remove(key);
        Prices.publish();
        // an unreadable line stays as it is
        Jsonl.rewrite(file("shops.jsonl"), lines -> {
            lines.removeIf(
                    line -> parse(List.of(line)).stream().anyMatch(r -> r.key().equals(key)));
            return lines;
        });
        writeSeen();
    }

    private ShopLog() {}
}
