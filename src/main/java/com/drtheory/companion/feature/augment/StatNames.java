package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * DR stat keys ↔ tooltip labels, and the attributes each kind of gear can roll — from 703 distinct items captured on
 * 26.3 (2026-11-28), most common first. Augments land only on an item's own bonus stats; the catalog just shows what
 * else that kind of item can carry.
 */
public final class StatNames {

    private static final Map<String, String> LABELS = load();

    /** {@code data/stat_names.json}: {@code {"stats": [{"key", "label"}]}}. */
    private static Map<String, String> load() {
        Map<String, String> m = new HashMap<>();
        JsonObject doc = BundledJson.object("/assets/drtcompanion/data/stat_names.json");
        if (doc != null && doc.has("stats"))
            for (JsonElement e : doc.getAsJsonArray("stats")) {
                JsonObject o = e.getAsJsonObject();
                m.put(o.get("key").getAsString(), o.get("label").getAsString());
            }
        return Map.copyOf(m);
    }

    /** "dr:vs_monsters" → "vs. MONSTERS"; unknown keys prettified ("dr:new_stat" → "NEW STAT"). */
    public static String label(String key) {
        String l = LABELS.get(key);
        return l != null ? l : key.replaceFirst("^dr:", "").replace('_', ' ').toUpperCase(Locale.ROOT);
    }

    private StatNames() {}
}
