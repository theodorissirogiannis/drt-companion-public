package com.drtheory.companion.feature.map;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/**
 * Small least-recently-used map with a bound, an eviction callback (save dirty tile / release GPU texture) and a veto
 * for entries that must stay (tiles still loading). Not thread safe: the map module uses it on the main thread only.
 */
public final class LruCache<K, V> {

    private final LinkedHashMap<K, V> map = new LinkedHashMap<>(64, 0.75f, true);
    private final int max;
    private final BiConsumer<K, V> onEvict;
    private final BiPredicate<K, V> canEvict;

    public LruCache(int max, BiConsumer<K, V> onEvict) {
        this(max, onEvict, (k, v) -> true);
    }

    public LruCache(int max, BiConsumer<K, V> onEvict, BiPredicate<K, V> canEvict) {
        if (max < 1) throw new IllegalArgumentException("max < 1");
        this.max = max;
        this.onEvict = onEvict;
        this.canEvict = canEvict;
    }

    /** Looks up and marks as most recently used. */
    public V get(K key) {
        return map.get(key);
    }

    public void put(K key, V value) {
        V old = map.put(key, value);
        if (old != null && old != value) onEvict.accept(key, old);
        trim();
    }

    /** Removes one entry (calls the eviction callback). */
    public V remove(K key) {
        V v = map.remove(key);
        if (v != null) onEvict.accept(key, v);
        return v;
    }

    /** Evicts the least recently used evictable entries until the bound holds again. */
    private void trim() {
        if (map.size() <= max) return;
        Iterator<Map.Entry<K, V>> it = map.entrySet().iterator();
        while (map.size() > max && it.hasNext()) {
            Map.Entry<K, V> e = it.next();
            if (!canEvict.test(e.getKey(), e.getValue())) continue;
            K k = e.getKey();
            V v = e.getValue();
            it.remove();
            onEvict.accept(k, v);
        }
    }

    /** Re-checks the bound (call after entries became evictable, e.g. a load finished). */
    public void retrim() {
        trim();
    }

    /** Evicts everything (callbacks run). */
    public void clear() {
        List<Map.Entry<K, V>> all = entries();
        map.clear();
        for (Map.Entry<K, V> e : all) onEvict.accept(e.getKey(), e.getValue());
    }

    public int size() {
        return map.size();
    }

    /** Snapshot of the entries, least recently used first. */
    public List<Map.Entry<K, V>> entries() {
        List<Map.Entry<K, V>> out = new ArrayList<>(map.size());
        for (Map.Entry<K, V> e : map.entrySet()) out.add(new AbstractMap.SimpleEntry<>(e.getKey(), e.getValue()));
        return out;
    }
}
