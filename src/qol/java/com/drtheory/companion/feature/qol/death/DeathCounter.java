package com.drtheory.companion.feature.qol.death;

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
 * {@code deaths.json}: how many times each character has died since the mod started counting, as
 * {@code {"version":1,"characters":{"<id>":{"deaths":N}}}}. The key is the same one-way digest of the player's id as in
 * {@code tierlock.json}, never the id. Every ten deaths of a character the "every tenth death" message may be chosen. A file that does
 * not parse is kept as {@code .bad-<epoch>} and read as empty ({@link JsonStore}).
 */
public final class DeathCounter {

    public static final String FILE = "deaths.json";
    public static final Schema SCHEMA = Schema.of(1);

    private static final JsonStore<Map<String, Integer>> STORE = JsonStore.of(
                    DeathCounter::parse, DeathCounter::render, TreeMap::new)
            .versioned(SCHEMA);

    /** Every character in the file; empty when there is none. */
    public static Map<String, Integer> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    /** Adds one death to the character and writes the file; returns the character's count. */
    public static int increment(File dir, String character) {
        Map<String, Integer> all = new TreeMap<>(read(dir));
        int n = all.getOrDefault(character, 0) + 1;
        all.put(character, n);
        STORE.save(new File(dir, FILE), all);
        return n;
    }

    static Map<String, Integer> parse(String text) {
        Map<String, Integer> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            out.put(c.getKey(), o.has("deaths") ? Math.max(0, o.get("deaths").getAsInt()) : 0);
        }
        return out;
    }

    static String render(Map<String, Integer> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, Integer> c : all.entrySet()) {
            JsonObject o = new JsonObject();
            o.addProperty("deaths", c.getValue());
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }

    private DeathCounter() {}
}
