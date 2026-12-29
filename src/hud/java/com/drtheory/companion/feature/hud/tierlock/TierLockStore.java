package com.drtheory.companion.feature.hud.tierlock;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * {@code tierlock.json}: what {@code /tierlock} told, per character, as {@code {"version":1,"characters":{"<id>":{"read","usable",
 * "unlocked":[2,3],"timed":{"4":<epoch ms the timer ends>},"needs":{"4":{"dungeon","level"}}}}}}. The key is a one-way digest of the
 * player's id, never the id. A file that does not parse is kept as {@code .bad-<epoch>} and read as empty ({@link JsonStore}).
 */
public final class TierLockStore {

    public static final String FILE = "tierlock.json";
    public static final Schema SCHEMA = Schema.of(1);

    private static final JsonStore<Map<String, TierLock.Snapshot>> STORE = JsonStore.of(
                    TierLockStore::parse, TierLockStore::render, TreeMap::new)
            .versioned(SCHEMA);

    /** Every character in the file; empty when there is none. */
    public static Map<String, TierLock.Snapshot> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    public static void write(File dir, Map<String, TierLock.Snapshot> all) {
        STORE.save(new File(dir, FILE), all);
    }

    private static Map<String, TierLock.Snapshot> parse(String text) {
        Map<String, TierLock.Snapshot> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            TreeSet<Integer> unlocked = new TreeSet<>();
            if (o.has("unlocked")) for (JsonElement e : o.getAsJsonArray("unlocked")) unlocked.add(e.getAsInt());
            Map<Integer, Long> timed = new TreeMap<>();
            if (o.has("timed"))
                for (Map.Entry<String, JsonElement> e :
                        o.getAsJsonObject("timed").entrySet())
                    timed.put(Integer.parseInt(e.getKey()), e.getValue().getAsLong());
            Map<Integer, TierLock.Need> needs = new TreeMap<>();
            if (o.has("needs"))
                for (Map.Entry<String, JsonElement> e :
                        o.getAsJsonObject("needs").entrySet()) {
                    JsonObject n = e.getValue().getAsJsonObject();
                    needs.put(
                            Integer.parseInt(e.getKey()),
                            new TierLock.Need(
                                    n.has("dungeon") && !n.get("dungeon").isJsonNull()
                                            ? n.get("dungeon").getAsString()
                                            : null,
                                    n.has("level") ? n.get("level").getAsInt() : 0));
                }
            out.put(
                    c.getKey(),
                    new TierLock.Snapshot(
                            o.has("read") && o.get("read").getAsBoolean(),
                            o.has("usable") ? o.get("usable").getAsInt() : 0,
                            unlocked,
                            timed,
                            needs));
        }
        return out;
    }

    private static String render(Map<String, TierLock.Snapshot> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, TierLock.Snapshot> c : all.entrySet()) {
            TierLock.Snapshot s = c.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("read", s.read());
            o.addProperty("usable", s.usableByLevel());
            JsonArray un = new JsonArray();
            s.unlocked().forEach(un::add);
            o.add("unlocked", un);
            JsonObject timed = new JsonObject();
            s.timedAt().forEach((t, at) -> timed.addProperty(String.valueOf(t), at));
            o.add("timed", timed);
            JsonObject needs = new JsonObject();
            s.needs().forEach((t, n) -> {
                JsonObject j = new JsonObject();
                if (n.dungeon() != null) j.addProperty("dungeon", n.dungeon());
                j.addProperty("level", n.level());
                needs.add(String.valueOf(t), j);
            });
            o.add("needs", needs);
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }

    private TierLockStore() {}
}
