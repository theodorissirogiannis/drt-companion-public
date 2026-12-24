package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's named keys, kept in {@code drt-companion/dungeon/keys.json}: {@code {"version":1,"keys":[{"tier":5,"name":"Farm","mods":
 * {"MONSTER_RARITY":2,"TWINNED":1}}]}}. A key belongs to one dungeon (its tier, 1 to 5) and maps modifier types to quantities. The session's
 * list is edited through {@link #commit}; {@link #read} / {@link #write} are the pure file helpers (tested).
 */
public final class KeyStore {

    /** {@code keys.json}'s version. */
    public static final Schema SCHEMA = Schema.of(1);

    /** The folder under the data root. */
    static final String FOLDER = DataLayout.DUNGEON;

    /**
     * One key.
     *
     * @param tier the dungeon's tier, 1 to 5
     * @param name the player's name for it
     * @param mods modifier type to quantity (at least 1), in the order they were added
     */
    public record Key(int tier, String name, Map<String, Integer> mods) {
        public Key {
            mods = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(mods));
        }

        /** This key under another name. */
        public Key named(String n) {
            return new Key(tier, n, mods);
        }

        /** This key with {@code type} at {@code quantity} (removed when 0 or less). */
        public Key with(String type, int quantity) {
            Map<String, Integer> m = new LinkedHashMap<>(mods);
            if (quantity <= 0) m.remove(type);
            else m.put(type, quantity);
            return new Key(tier, name, m);
        }

        /** The quantity of {@code type}, 0 when the key has none. */
        public int quantity(String type) {
            return mods.getOrDefault(type, 0);
        }

        JsonElement toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("tier", tier);
            o.addProperty("name", name);
            JsonObject m = new JsonObject();
            mods.forEach(m::addProperty);
            o.add("mods", m);
            return o;
        }

        /** A key from a row of the file; null when the row is not a key (it is skipped). */
        static Key fromJson(JsonElement e) {
            if (!e.isJsonObject()) return null;
            JsonObject o = e.getAsJsonObject();
            if (!o.has("tier") || !o.has("name") || !o.get("tier").isJsonPrimitive()) return null;
            int tier = o.get("tier").getAsInt();
            if (tier < 1 || tier > 5) return null;
            Map<String, Integer> mods = new LinkedHashMap<>();
            if (o.has("mods") && o.get("mods").isJsonObject())
                for (Map.Entry<String, JsonElement> m :
                        o.getAsJsonObject("mods").entrySet()) {
                    int q = m.getValue().getAsInt();
                    if (q > 0) mods.put(m.getKey(), q);
                }
            return new Key(tier, o.get("name").getAsString(), mods);
        }
    }

    private static final ListStore<Key> STORE =
            new ListStore<>("keys", SCHEMA, Key::toJson, Key::fromJson, false, KeyStore::file);

    private KeyStore() {}

    private static File file() {
        File dir = DataDirs.of(FOLDER);
        return dir == null ? null : new File(dir, "keys.json");
    }

    /** The keys in a file; empty when there is none, or when it cannot be read (it is then kept as {@code .bad-<epoch>}). */
    public static List<Key> read(File f) {
        return STORE.read(f);
    }

    /** Writes the keys to a file. */
    public static void write(File f, List<Key> keys) {
        STORE.write(f, keys);
    }

    /** Every key of the session. */
    public static List<Key> all() {
        return STORE.items();
    }

    /** The keys of one dungeon, in the order they were made. */
    public static List<Key> of(int tier) {
        List<Key> out = new ArrayList<>();
        for (Key k : all()) if (k.tier() == tier) out.add(k);
        return out;
    }

    /** Appends a key; returns the new list's index among {@code key.tier()}'s keys. */
    public static synchronized int add(Key key) {
        List<Key> l = new ArrayList<>(all());
        l.add(key);
        STORE.commit(l);
        return of(key.tier()).size() - 1;
    }

    /** Replaces the {@code index}-th key of {@code tier} (when there is one). */
    public static synchronized void replace(int tier, int index, Key key) {
        int at = position(tier, index);
        if (at < 0) return;
        List<Key> l = new ArrayList<>(all());
        l.set(at, key);
        STORE.commit(l);
    }

    /** Removes the {@code index}-th key of {@code tier} (when there is one). */
    public static synchronized void remove(int tier, int index) {
        int at = position(tier, index);
        if (at < 0) return;
        List<Key> l = new ArrayList<>(all());
        l.remove(at);
        STORE.commit(l);
    }

    private static int position(int tier, int index) {
        int seen = 0;
        List<Key> l = all();
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).tier() != tier) continue;
            if (seen++ == index) return i;
        }
        return -1;
    }

    /** A name for a new key of {@code tier} that no key of it has yet ("Key 1", "Key 2" …). */
    public static String freshName(int tier) {
        List<Key> keys = of(tier);
        for (int n = keys.size() + 1; ; n++) {
            String name = "Key " + n;
            if (keys.stream().noneMatch(k -> k.name().equals(name))) return name;
        }
    }
}
