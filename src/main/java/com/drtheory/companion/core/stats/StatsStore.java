package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.RiftTitan;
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
 * {@code statistics/statistics.json}: the Statistics module's own counts per character, as
 * {@code {"version":1,"characters":{"<id>":{"seeded":false,"rows":{"T1|elite=false,tier=3":{"trials":120,"hits":9,"ifHits":1,"weight":123.5}}}}}}.
 * The id is {@code Identity.characterKey} (a one-way digest, with {@code -test} on the test shards, so test-shard play is counted apart),
 * never the player id or name. A row with no counts is not written. A file that does not parse is kept as {@code .bad-<epoch>} and read as
 * empty ({@link JsonStore}).
 */
public final class StatsStore {

    public static final String FILE = "statistics.json";
    public static final Schema SCHEMA = Schema.of(1);
    private static final int LOOT_RULES = 4;

    private static final JsonStore<Map<String, StatsModel>> STORE =
            JsonStore.of(StatsStore::parse, StatsStore::render, TreeMap::new).versioned(SCHEMA);

    private StatsStore() {}

    /** Every character in the file; empty when there is none. */
    public static Map<String, StatsModel> read(File dir) {
        return STORE.load(new File(dir, FILE));
    }

    public static void write(File dir, Map<String, StatsModel> all) {
        STORE.save(new File(dir, FILE), all);
    }

    /** The file's size in bytes, 0 when there is none. */
    public static long sizeOnDisk(File dir) {
        File f = new File(dir, FILE);
        return f.isFile() ? f.length() : 0;
    }

    static Map<String, StatsModel> parse(String text) {
        Map<String, StatsModel> out = new TreeMap<>();
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        if (!root.has("characters")) return out;
        for (Map.Entry<String, JsonElement> c :
                root.getAsJsonObject("characters").entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            StatsModel m = new StatsModel();
            if (o.has("seeded")) m.seeded(o.get("seeded").getAsBoolean());
            m.repairedLoot(num(o, "lootRules") >= LOOT_RULES);
            if (o.has("rows"))
                for (Map.Entry<String, JsonElement> r :
                        o.getAsJsonObject("rows").entrySet()) {
                    JsonObject j = r.getValue().getAsJsonObject();
                    String key = canonicalTitanKey(r.getKey());
                    StatsModel.Counts existing = m.find(key);
                    long trials = Math.max(existing == null ? 0 : existing.trials(), num(j, "trials"));
                    long hits = (existing == null ? 0 : existing.hits()) + num(j, "hits");
                    long ifHits = (existing == null ? 0 : existing.ifHits()) + num(j, "ifHits");
                    double weight = Math.max(existing == null ? 0 : existing.weight(), weight(j));
                    m.put(key, trials, hits, ifHits, weight);
                }
            out.put(c.getKey(), m);
        }
        return out;
    }

    /** Consolidates old rarity labels with the canonical Titan grade without duplicating trials. */
    private static String canonicalTitanKey(String key) {
        if (!"T10".equals(StatsKey.table(key))) return key;
        Map<String, String> fields = StatsKey.fields(key);
        String grade = fields.get("grade");
        if (grade == null) return key;
        String canonical = RiftTitan.grade(grade);
        if ("unknown".equals(canonical)) return key;
        fields.put("grade", canonical);
        return StatsKey.of("T10", fields);
    }

    private static double weight(JsonObject o) {
        return o.has("weight") ? o.get("weight").getAsDouble() : 0;
    }

    private static long num(JsonObject o, String name) {
        return o.has(name) ? o.get(name).getAsLong() : 0;
    }

    static String render(Map<String, StatsModel> all) {
        JsonObject root = SCHEMA.header();
        JsonObject chars = new JsonObject();
        for (Map.Entry<String, StatsModel> c : all.entrySet()) {
            JsonObject o = new JsonObject();
            o.addProperty("seeded", c.getValue().seeded());
            if (c.getValue().repairedLoot()) o.addProperty("lootRules", LOOT_RULES);
            JsonObject rows = new JsonObject();
            for (Map.Entry<String, StatsModel.Counts> r : c.getValue().rows().entrySet()) {
                StatsModel.Counts n = r.getValue();
                if (n.isEmpty()) continue;
                JsonObject j = new JsonObject();
                j.addProperty("trials", n.trials());
                j.addProperty("hits", n.hits());
                if (n.ifHits() != 0) j.addProperty("ifHits", n.ifHits());
                if (n.weight() != 0) j.addProperty("weight", Math.round(n.weight() * 1000) / 1000.0);
                rows.add(r.getKey(), j);
            }
            o.add("rows", rows);
            chars.add(c.getKey(), o);
        }
        root.add("characters", chars);
        return Gsons.PRETTY.toJson(root);
    }
}
