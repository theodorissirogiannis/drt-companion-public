package com.drtheory.companion.feature.hud.objectives;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code headhunter.json}: the last known Headhunter coins per character, as
 * {@code {"version":1,"characters":{"<id>":{"yours":N,"guilds":{"<guild tag, lower case>":N}}}}}. The key is the same one-way digest of the
 * player's id as in {@code tierlock.json} and {@code deaths.json}, never the id; the guild's pool is kept per guild tag, so a character who
 * changes guild does not see the old guild's coins. A file that does not parse is kept as {@code .bad-<epoch>} and read as empty
 * ({@link JsonStore}).
 */
public final class HeadhunterStore {

    public static final String FILE = "headhunter.json";
    public static final Schema SCHEMA = Schema.of(1);

    /** One character's coins: their own and each guild's. */
    public static final class Entry {
        public long yours = -1;
        public final Map<String, Long> guilds = new TreeMap<>();
    }

    private static final JsonStore<Map<String, Entry>> STORE = JsonStore.of(
                    HeadhunterStore::parse, HeadhunterStore::render, TreeMap::new)
            .versioned(SCHEMA);

    /** Every character in the file; empty when there is none. */
    public static Map<String, Entry> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    public static void write(File dir, Map<String, Entry> all) {
        STORE.save(new File(dir, FILE), all);
    }

    static Map<String, Entry> parse(String text) {
        Map<String, Entry> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            Entry e = new Entry();
            e.yours = o.has("yours") ? Math.max(-1, o.get("yours").getAsLong()) : -1;
            if (o.has("guilds"))
                for (Map.Entry<String, JsonElement> g :
                        o.getAsJsonObject("guilds").entrySet())
                    e.guilds.put(g.getKey(), Math.max(0, g.getValue().getAsLong()));
            out.put(c.getKey(), e);
        }
        return out;
    }

    static String render(Map<String, Entry> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, Entry> c : all.entrySet()) {
            JsonObject o = new JsonObject();
            o.addProperty("yours", c.getValue().yours);
            JsonObject g = new JsonObject();
            c.getValue().guilds.forEach(g::addProperty);
            o.add("guilds", g);
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }

    private HeadhunterStore() {}
}
