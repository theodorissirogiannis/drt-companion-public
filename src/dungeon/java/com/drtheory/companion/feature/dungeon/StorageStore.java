package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The modifier items last seen in DR's {@code Dungeons and Realms (n/m)} storage, kept in {@code drt-companion/dungeon/storage.json}:
 * {@code {"version":1,"pages":[{"page":"1/2","tier":5,"mods":{"FLIGHT_MASTER":3}}]}}. One row per storage page and dungeon; a page seen
 * again replaces all of its rows.
 */
public final class StorageStore {

    /** {@code storage.json}'s version. */
    public static final Schema SCHEMA = Schema.of(1);

    /**
     * One row.
     *
     * @param page the page as the title names it ({@code "1/2"})
     * @param tier the dungeon's tier, 1 to 5
     * @param mods modifier type to count (at least 1)
     */
    record Page(String page, int tier, Map<String, Integer> mods) {
        Page {
            mods = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(mods));
        }

        JsonElement toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("page", page);
            o.addProperty("tier", tier);
            JsonObject m = new JsonObject();
            mods.forEach(m::addProperty);
            o.add("mods", m);
            return o;
        }

        /** A row of the file; null when it is not one (it is skipped). */
        static Page fromJson(JsonElement e) {
            if (!e.isJsonObject()) return null;
            JsonObject o = e.getAsJsonObject();
            if (!o.has("page") || !o.has("tier") || !o.get("tier").isJsonPrimitive()) return null;
            int tier = o.get("tier").getAsInt();
            if (tier < 1 || tier > 5) return null;
            Map<String, Integer> mods = new LinkedHashMap<>();
            if (o.has("mods") && o.get("mods").isJsonObject())
                for (Map.Entry<String, JsonElement> m :
                        o.getAsJsonObject("mods").entrySet()) {
                    int q = m.getValue().getAsInt();
                    if (q > 0) mods.put(m.getKey(), q);
                }
            return new Page(o.get("page").getAsString(), tier, mods);
        }
    }

    private static final ListStore<Page> STORE =
            new ListStore<>("pages", SCHEMA, Page::toJson, Page::fromJson, false, StorageStore::file);

    private StorageStore() {}

    private static File file() {
        File dir = DataDirs.of(DataLayout.DUNGEON);
        return dir == null ? null : new File(dir, "storage.json");
    }

    /** The rows in a file; empty when there is none or it cannot be read (kept as {@code .bad-<epoch>}). */
    static List<Page> read(File f) {
        return STORE.read(f);
    }

    /** Writes the rows to a file. */
    static void write(File f, List<Page> pages) {
        STORE.write(f, pages);
    }

    /** The rows of the session. */
    static List<Page> all() {
        return STORE.items();
    }

    /** The counts of dungeon {@code tier} over every page seen: modifier type to count. */
    static Map<String, Integer> counts(int tier) {
        return counts(all(), tier);
    }

    /** {@link #counts(int)} over given rows. */
    static Map<String, Integer> counts(List<Page> pages, int tier) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Page p : pages) if (p.tier() == tier) p.mods().forEach((t, n) -> out.merge(t, n, Integer::sum));
        return out;
    }

    /** The rows of one page. */
    static List<Page> rowsOf(List<Page> pages, String page, Map<Integer, Map<String, Integer>> byTier) {
        List<Page> out = new ArrayList<>();
        byTier.forEach((tier, mods) -> {
            if (!mods.isEmpty()) out.add(new Page(page, tier, mods));
        });
        return out;
    }

    /** {@code pages} with the rows of {@code page} replaced by {@code byTier} (tier to type to count). */
    static List<Page> replaced(List<Page> pages, String page, Map<Integer, Map<String, Integer>> byTier) {
        List<Page> out = new ArrayList<>();
        for (Page p : pages) if (!p.page().equals(page)) out.add(p);
        out.addAll(rowsOf(List.of(), page, byTier));
        return out;
    }

    /** Stores what {@code page} holds now; false when it already was stored so (nothing is written). */
    static synchronized boolean replacePage(String page, Map<Integer, Map<String, Integer>> byTier) {
        List<Page> old = all();
        List<Page> same = new ArrayList<>();
        for (Page p : old) if (p.page().equals(page)) same.add(p);
        if (same.equals(rowsOf(old, page, byTier))) return false;
        STORE.commit(replaced(old, page, byTier));
        return true;
    }
}
