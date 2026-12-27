package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.RunCounters;
import com.drtheory.companion.core.io.Json;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** category -> key -> count. Categories keep insertion order; keys are sorted for readable output. */
public final class Counters {

    private final Map<String, Map<String, Long>> data = new LinkedHashMap<>();

    public void add(String category, String key, long n) {
        if (key == null) key = "unknown";
        if (RunCounters.AnnouncedGearBySlot.CAT.equals(category)) key = RunCounters.AnnouncedGearBySlot.normalise(key);
        Map<String, Long> m = data.get(category);
        if (m == null) data.put(category, m = new TreeMap<String, Long>());
        Long v = m.get(key);
        m.put(key, (v == null ? 0 : v) + n);
    }

    public void inc(String category, String key) {
        add(category, key, 1);
    }

    /** Pre-create a key at 0 so reference entries (every fish / ore type) always appear. */
    public void seed(String category, String key) {
        add(category, key, 0);
    }

    public long get(String category, String key) {
        Map<String, Long> m = data.get(category);
        Long v = m == null ? null : m.get(key);
        return v == null ? 0 : v;
    }

    /** Copy of one category's key -> count map (empty when missing). */
    public Map<String, Long> map(String category) {
        Map<String, Long> m = data.get(category);
        return m == null ? new TreeMap<String, Long>() : new TreeMap<String, Long>(m);
    }

    public long total(String category) {
        Map<String, Long> m = data.get(category);
        long t = 0;
        if (m != null) for (Long v : m.values()) t += v;
        return t;
    }

    public String toJson() {
        Json root = Json.obj();
        for (Map.Entry<String, Map<String, Long>> c : data.entrySet()) {
            Json o = Json.obj();
            for (Map.Entry<String, Long> e : c.getValue().entrySet()) o.put(e.getKey(), e.getValue());
            root.put(c.getKey(), o);
        }
        return root.toString();
    }
}
