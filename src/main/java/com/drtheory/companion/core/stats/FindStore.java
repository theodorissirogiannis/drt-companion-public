package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.stats.Find;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * {@code capture/finds.json}: the last Item, Gem and Key Find breakdown read from the Profile menu, per character, as
 * {@code {"version":1,"characters":{"<key>":{"sources":{"ITEM":{"[+6] Helmet":7.0}},"slots":{"head":"[+6] Helmet"},"trinkets":["Amulet of Fortune"]}}}}.
 * The key is {@code Identity.characterKey} (a one-way digest, with {@code -test} on the test shards), never the player id. {@code slots}
 * is the armor label each slot held at the last change, so the next session knows which share to replace when a slot changed in between; {@code trinkets} are the sources that are trinkets, so one taken off is dropped.
 * A file that does not parse is kept as {@code .bad-<epoch>} and read as empty ({@link JsonStore}).
 */
public final class FindStore {

    public static final String FILE = "finds.json";
    public static final Schema SCHEMA = Schema.of(1);

    /** One character's saved state. */
    public record Saved(Map<Find, Map<String, Double>> sources, Map<String, String> slots, Set<String> trinkets) {
        public Saved() {
            this(new EnumMap<>(Find.class), new TreeMap<>(), new TreeSet<>());
        }
    }

    private static final JsonStore<Map<String, Saved>> STORE =
            JsonStore.of(FindStore::parse, FindStore::render, TreeMap::new).versioned(SCHEMA);

    private FindStore() {}

    /** Every character in the file; empty when there is none. */
    public static Map<String, Saved> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    public static void write(File dir, Map<String, Saved> all) {
        STORE.save(new File(dir, FILE), all);
    }

    static Map<String, Saved> parse(String text) {
        Map<String, Saved> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            Saved s = new Saved();
            if (o.has("sources"))
                for (Find f : Find.values()) {
                    JsonObject src = o.getAsJsonObject("sources").getAsJsonObject(f.name());
                    if (src == null) continue;
                    Map<String, Double> m = new LinkedHashMap<>();
                    src.entrySet().forEach(e -> m.put(e.getKey(), e.getValue().getAsDouble()));
                    s.sources().put(f, m);
                }
            if (o.has("slots"))
                o.getAsJsonObject("slots")
                        .entrySet()
                        .forEach(e -> s.slots().put(e.getKey(), e.getValue().getAsString()));
            if (o.has("trinkets"))
                o.getAsJsonArray("trinkets").forEach(e -> s.trinkets().add(e.getAsString()));
            out.put(c.getKey(), s);
        }
        return out;
    }

    static String render(Map<String, Saved> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, Saved> c : all.entrySet()) {
            JsonObject o = new JsonObject();
            JsonObject sources = new JsonObject();
            c.getValue().sources().forEach((f, m) -> {
                JsonObject j = new JsonObject();
                m.forEach(j::addProperty);
                sources.add(f.name(), j);
            });
            o.add("sources", sources);
            JsonObject slots = new JsonObject();
            c.getValue().slots().forEach(slots::addProperty);
            o.add("slots", slots);
            JsonArray trinkets = new JsonArray();
            c.getValue().trinkets().forEach(trinkets::add);
            o.add("trinkets", trinkets);
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }
}
