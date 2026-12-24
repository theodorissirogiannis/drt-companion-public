package com.drtheory.companion.feature.capture.model;

import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Reads of a stored run row (pure): a string field, a counter and a category's non-zero entries. */
public final class RunRows {

    private RunRows() {}

    /** The string field {@code k}, or null when it is missing or null. */
    public static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    /** counters[cat][key] as a long (0 when missing). */
    public static long c(JsonObject row, String cat, String key) {
        try {
            JsonObject cs = row.getAsJsonObject("counters").getAsJsonObject(cat);
            return cs != null && cs.has(key) ? cs.get(key).getAsLong() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Non-zero entries of counters[cat], biggest first, keys starting with "_" skipped. */
    public static List<Map.Entry<String, Long>> nonZero(JsonObject row, String cat) {
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        try {
            JsonObject cs = row.getAsJsonObject("counters").getAsJsonObject(cat);
            if (cs == null) return out;
            for (Map.Entry<String, JsonElement> e : cs.entrySet()) {
                long v = e.getValue().getAsLong();
                if (v != 0 && !e.getKey().startsWith("_"))
                    out.add(new AbstractMap.SimpleEntry<String, Long>(e.getKey(), v));
            }
        } catch (Exception err) {
            Failures.skipped("RunStore.nonZero", err);
        }
        Collections.sort(out, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        return out;
    }
}
