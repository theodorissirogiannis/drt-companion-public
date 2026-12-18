package com.drtheory.companion.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Items stored once per file (3.1.3, file format "items by reference"): in {@code containers.jsonl} and {@code snapshots.jsonl} the
 * full item object ({@code ItemRecord.toJson}: name, lore, nbt, snbt, components ...) is written the first time its content is seen in a file, with an extra
 * {@code "ih"} field (the content hash, SHA-1 of the item without its {@code count}); every later row that holds the same item (same content, any count)
 * writes {@code {"ref":"<ih>","count":n}} in its place. A reader rebuilds the full row with {@link Resolver}; the definition always comes
 * earlier in the same file, because the writer only refers to what it wrote since it opened the file.
 *
 * <p>A row without {@code ih} or {@code ref} is a plain old row and reads as it is. A 3.0.0 jar never reads these two files; the repo scripts read them
 * through {@code scripts/jsonl_io.py}, which does the same as {@link Resolver}.
 */
public final class ItemRefs {

    /** The content hash a first (full) occurrence carries. */
    public static final String HASH = "ih";

    /** The key of a reference. */
    public static final String REF = "ref";

    /** The most hashes a writer remembers; beyond this it forgets them all and writes full items again (always safe). */
    static final int MAX_SEEN = 40_000;

    /** What a writer has written in full to its file since it opened it. */
    public static final class Seen {
        private final Set<String> hashes = new HashSet<>();

        boolean add(String hash) {
            if (hashes.size() >= MAX_SEEN) hashes.clear();
            return hashes.add(hash);
        }

        public int size() {
            return hashes.size();
        }
    }

    /** True for the object {@code ItemRecord.toJson} writes (and only that: the compact items of entities are small and stay as they are). */
    static boolean isItem(JsonObject o) {
        return o.has("id") && o.has("nbtHash") && o.has("components") && o.has("snbt");
    }

    /**
     * The line with every item that {@code seen} already holds replaced by a reference, and every other item given its {@code ih}. A line that has no item
     * (or is not an object) comes back as it is.
     */
    public static String compact(String line, Seen seen) {
        if (!line.contains("\"components\"")) return line;
        JsonObject row = Jsonl.object(line);
        if (row == null) return line;
        boolean[] changed = {false};
        walk(row, seen, changed);
        return changed[0] ? row.toString() : line;
    }

    private static void walk(JsonElement e, Seen seen, boolean[] changed) {
        if (e instanceof JsonObject o) {
            for (Map.Entry<String, JsonElement> kv : new ArrayList<>(o.entrySet())) {
                JsonElement v = kv.getValue();
                if (v instanceof JsonObject c && isItem(c)) {
                    o.add(kv.getKey(), compactItem(c, seen));
                    changed[0] = true;
                } else {
                    walk(v, seen, changed);
                }
            }
        } else if (e instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                JsonElement v = a.get(i);
                if (v instanceof JsonObject c && isItem(c)) {
                    a.set(i, compactItem(c, seen));
                    changed[0] = true;
                } else {
                    walk(v, seen, changed);
                }
            }
        }
    }

    private static JsonObject compactItem(JsonObject item, Seen seen) {
        JsonElement count = item.remove("count");
        String hash = hash(item.toString());
        if (count != null) item.add("count", count);
        if (seen.add(hash)) {
            item.addProperty(HASH, hash);
            return item;
        }
        JsonObject ref = new JsonObject();
        ref.addProperty(REF, hash);
        if (count != null) ref.add("count", count);
        return ref;
    }

    /** 20 hex digits of the SHA-1 of {@code s}. */
    static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder(20);
            for (int i = 0; i < 10; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // SHA-1 is in every JRE
        }
    }

    /**
     * Rebuilds full rows of one file, fed in file order: an item with {@code ih} is remembered (and loses the field), a reference is replaced by a copy of the
     * remembered item with the reference's {@code count}. A reference that was never defined (the file was cut at the front) is left as it is. One resolver per file.
     */
    public static final class Resolver {
        private final Map<String, JsonObject> defs = new HashMap<>();

        /** {@code row} with every reference resolved (changed in place, returned for chaining). */
        public JsonObject resolve(JsonObject row) {
            walk(row);
            return row;
        }

        private JsonObject item(JsonObject o) {
            if (o.has(HASH) && isItem(o)) {
                String h = o.get(HASH).getAsString();
                o.remove(HASH);
                defs.put(h, o.deepCopy());
                return o;
            }
            if (o.has(REF) && !o.has("id") && o.get(REF).isJsonPrimitive()) {
                JsonObject def = defs.get(o.get(REF).getAsString());
                if (def == null) return o;
                JsonObject full = def.deepCopy();
                if (o.has("count")) full.add("count", o.get("count"));
                return full;
            }
            return null;
        }

        private void walk(JsonElement e) {
            if (e instanceof JsonObject o) {
                for (Map.Entry<String, JsonElement> kv : new ArrayList<>(o.entrySet())) {
                    JsonElement v = kv.getValue();
                    JsonObject r = v instanceof JsonObject c ? item(c) : null;
                    if (r != null) o.add(kv.getKey(), r);
                    else walk(v);
                }
            } else if (e instanceof JsonArray a) {
                for (int i = 0; i < a.size(); i++) {
                    JsonElement v = a.get(i);
                    JsonObject r = v instanceof JsonObject c ? item(c) : null;
                    if (r != null) a.set(i, r);
                    else walk(v);
                }
            }
        }

        public int definitions() {
            return defs.size();
        }
    }

    /** The rows of the lines (file order), references resolved; a line that is not an object is left out. */
    public static List<JsonObject> resolveAll(Iterable<String> lines) {
        Resolver r = new Resolver();
        List<JsonObject> out = new ArrayList<>();
        for (String l : lines) {
            JsonObject o = Jsonl.object(l);
            if (o != null) out.add(r.resolve(o));
        }
        return out;
    }

    private ItemRefs() {}
}
