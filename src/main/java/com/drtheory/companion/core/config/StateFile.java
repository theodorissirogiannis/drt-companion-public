package com.drtheory.companion.core.config;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * One file of what the mod learned or observed ({@code drt-companion/state/<name>.json}): a flat JSON object of keys to
 * strings or numbers next to its {@code version}. It is not a setting: the config holds the player's choices, this holds game data
 * (worn trinkets, learned cooldowns, joined events) that the mod keeps between launches.
 *
 * <p>Reading never writes. Every change that alters a value writes the file at once, on the calling thread (the files are small). Until
 * {@link #bind} gives the data folder the values live in memory only; {@code bind} then merges what was set meanwhile over what the file
 * holds, so nothing set before the folder was known is lost.
 */
public final class StateFile {

    /** The files' version. */
    public static final int VERSION = 1;

    private static final Schema SCHEMA = Schema.of(VERSION);

    private static final JsonStore<JsonObject> STORE =
            JsonStore.of(StateFile::parse, StateFile::render, JsonObject::new).versioned(SCHEMA);

    private final String name;
    private JsonObject values = new JsonObject();
    private @Nullable File file;
    private boolean existedOnDisk;

    StateFile(String name) {
        this.name = name;
    }

    private static JsonObject parse(String text) {
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        o.remove(Schema.KEY);
        return o;
    }

    private static String render(JsonObject values) {
        JsonObject o = SCHEMA.header();
        values.entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
        return Gsons.PRETTY.toJson(o) + "\n";
    }

    /** The file's name without folder, {@code <name>.json}. */
    public String fileName() {
        return name + ".json";
    }

    /**
     * Points the file at the state folder and reads it. The first time (the file was in memory only so far) what was set before stays and is
     * written over what the file held; binding again (another folder, the next launch in a test) starts from the file alone.
     */
    synchronized void bind(File stateDir) {
        boolean wasUnbound = file == null;
        file = new File(stateDir, fileName());
        existedOnDisk = file.isFile();
        JsonObject disk = STORE.load(file);
        boolean pending = wasUnbound && values.size() > 0;
        if (pending) values.entrySet().forEach(e -> disk.add(e.getKey(), e.getValue()));
        values = disk;
        if (pending) save();
    }

    /** Whether the file was on disk when it was bound (a first launch has none). */
    synchronized boolean existedOnDisk() {
        return existedOnDisk;
    }

    /** For tests: back to an empty, unbound file. */
    synchronized void unbind() {
        file = null;
        existedOnDisk = false;
        values = new JsonObject();
    }

    private void save() {
        if (file != null) STORE.save(file, values);
    }

    /** The string under {@code key}, {@code def} when absent. A number reads as its text. */
    public synchronized String getString(String key, String def) {
        JsonElement e = values.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        return e.getAsString();
    }

    /** The number under {@code key}, {@code def} when absent or not a number. */
    public synchronized int getInt(String key, int def) {
        JsonElement e = values.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            return e.getAsInt();
        } catch (NumberFormatException notANumber) {
            return def;
        }
    }

    /** Whether the key is present. */
    public synchronized boolean has(String key) {
        return values.has(key);
    }

    /** Sets a string and writes the file when it changed. */
    public synchronized void setString(String key, String v) {
        JsonElement old = values.get(key);
        if (old != null && old.isJsonPrimitive() && old.getAsString().equals(v)) return;
        values.addProperty(key, v);
        save();
    }

    /** Removes a key and writes the file when it was there. */
    public synchronized void remove(String key) {
        if (values.remove(key) != null) save();
    }

    /** Sets a number and writes the file when it changed. */
    public synchronized void setInt(String key, int v) {
        JsonElement old = values.get(key);
        if (old != null && old.isJsonPrimitive() && old.getAsJsonPrimitive().isNumber() && old.getAsInt() == v) return;
        values.addProperty(key, v);
        save();
    }

    /** The value under {@code key} as it is (an array, say), or null. */
    public synchronized @Nullable JsonElement element(String key) {
        JsonElement e = values.get(key);
        return e == null ? null : e.deepCopy();
    }

    /** Sets any value and writes the file. */
    public synchronized void setElement(String key, JsonElement v) {
        values.add(key, v.deepCopy());
        save();
    }

    /** Every string entry (a copy, in file order). */
    public synchronized Map<String, String> strings() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : values.entrySet())
            if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
        return out;
    }

    /** Takes the plain values of {@code from} (the migration from the config): only keys {@code accept} maps to a name, under that name. Returns how many. */
    synchronized int adopt(JsonObject from, UnaryOperator<String> accept) {
        int n = 0;
        for (Map.Entry<String, JsonElement> e : from.entrySet()) {
            String key = accept.apply(e.getKey());
            if (key == null || values.has(key)) continue;
            JsonElement v = e.getValue();
            if (v.isJsonPrimitive()) {
                values.add(key, v.getAsJsonPrimitive());
                n++;
            }
        }
        if (n > 0) save();
        return n;
    }

    /** Takes one value as it is when the key is not set yet; returns whether it did. */
    synchronized boolean adoptElement(String key, JsonElement v) {
        if (values.has(key)) return false;
        values.add(key, v.deepCopy());
        save();
        return true;
    }
}
