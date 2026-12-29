package com.drtheory.companion.core.dry;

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
 * {@code dry.json}: the dry counters per character, as
 * {@code {"version":1,"characters":{"<id>":{"seeded":<epoch ms>,"kills":{"T5":160,"E|Mayel, The Cruel":12},"marks":{"T5 RARE":{"at":120,"last":<epoch ms>,"drops":2}}}}}}.
 * The key is the same one-way digest of the player's id as in {@code tierlock.json} and {@code deaths.json}, never the id. A file that does
 * not parse is kept as {@code .bad-<epoch>} and read as empty ({@link JsonStore}).
 */
public final class DryStore {

    public static final String FILE = "dry.json";
    public static final Schema SCHEMA = Schema.of(1);

    private static final JsonStore<Map<String, DryModel>> STORE =
            JsonStore.of(DryStore::parse, DryStore::render, TreeMap::new).versioned(SCHEMA);

    /** Every character in the file; empty when there is none. */
    public static Map<String, DryModel> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    public static void write(File dir, Map<String, DryModel> all) {
        STORE.save(new File(dir, FILE), all);
    }

    /** The file's size in bytes, 0 when there is none. */
    public static long sizeOnDisk(File dir) {
        File f = new File(dir, FILE);
        return f.isFile() ? f.length() : 0;
    }

    static Map<String, DryModel> parse(String text) {
        Map<String, DryModel> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            DryModel m = new DryModel();
            if (o.has("seeded")) m.seededAt(o.get("seeded").getAsLong());
            if (o.has("lootSeeded")) m.lootSeededAt(o.get("lootSeeded").getAsLong());
            m.dungeonBinSeeded(
                    o.has("dungeonBinSeeded") && o.get("dungeonBinSeeded").getAsBoolean());
            m.professionSeeded(
                    o.has("professionSeeded") && o.get("professionSeeded").getAsBoolean());
            m.rules(o.has("rules") ? o.get("rules").getAsInt() : 1); // a file without it was written by the first rules
            if (o.has("kills"))
                for (Map.Entry<String, JsonElement> k :
                        o.getAsJsonObject("kills").entrySet())
                    m.putCounter(k.getKey(), Math.max(0, k.getValue().getAsLong()));
            if (o.has("marks"))
                for (Map.Entry<String, JsonElement> k :
                        o.getAsJsonObject("marks").entrySet()) {
                    JsonObject j = k.getValue().getAsJsonObject();
                    m.putMark(
                            k.getKey(),
                            new DryModel.Mark(
                                    j.has("at") ? Math.max(0, j.get("at").getAsLong()) : 0,
                                    j.has("last") ? Math.max(0, j.get("last").getAsLong()) : 0,
                                    j.has("drops") ? Math.max(0, j.get("drops").getAsLong()) : 0));
                }
            out.put(c.getKey(), m);
        }
        return out;
    }

    static String render(Map<String, DryModel> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, DryModel> c : all.entrySet()) {
            DryModel m = c.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("seeded", m.seededAt());
            o.addProperty("lootSeeded", m.lootSeededAt());
            o.addProperty("rules", m.rules());
            if (m.dungeonBinSeeded()) o.addProperty("dungeonBinSeeded", true);
            if (m.professionSeeded()) o.addProperty("professionSeeded", true);
            JsonObject kills = new JsonObject();
            m.counters().forEach(kills::addProperty);
            o.add("kills", kills);
            JsonObject marks = new JsonObject();
            m.marks().forEach((k, v) -> {
                JsonObject j = new JsonObject();
                j.addProperty("at", v.at());
                j.addProperty("last", v.last());
                j.addProperty("drops", v.drops());
                marks.add(k, j);
            });
            o.add("marks", marks);
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }

    private DryStore() {}
}
