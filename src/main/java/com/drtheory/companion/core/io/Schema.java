package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * The version of one kind of JSON object file and the steps that bring an older file up to it (P-13). A file says its version in
 * a top-level {@code "version"}, written first. A file without one is version 0, or the value of the file kind's legacy field
 * ({@code format}, {@code v}) when the kind has one; that field keeps being written next to {@code version}, so an older jar
 * reads the file as before.
 *
 * <p>A {@link Migration} is declared only where the content changes. Versions between which no step is declared have the same
 * content (the file only gets the new stamp), so a file moves from its version to the current one by applying, in order, the
 * step that starts at each version it passes. A step may skip versions ({@code from} 3, {@code to} 5).
 *
 * <p>{@link #upgrade} runs the steps on the text, in memory: the file is not touched. {@link JsonStore} and {@link ListStore} use it
 * on every load and keep the old file once as {@code <name>.v<N>.bak} first; the map pack reader uses it without a backup because
 * packs are never rewritten. Top-level arrays and entry-keyed maps are not wrapped: their versions live in the folder's
 * {@code migrations.json} ({@link FolderVersions}).
 */
public final class Schema {

    /** The key of a file's version. */
    public static final String KEY = "version";

    /** One step: turns the tree of a file at version {@code from} into the tree of version {@code to}. */
    public record Migration(int from, int to, UnaryOperator<JsonObject> step) {
        public Migration {
            if (to <= from) throw new IllegalArgumentException("a migration goes up: " + from + " -> " + to);
        }
    }

    /**
     * What {@link #upgrade} found.
     *
     * @param text the text to parse: the input itself when it needs no change, else the migrated tree, compact
     * @param from the version the file was at
     * @param stamped whether the file had a {@code version} of its own
     * @param newer the file's version is above the current one
     */
    public record Upgraded(String text, int from, boolean stamped, boolean migrated, boolean newer) {
        Upgraded(String text, int from, boolean stamped, boolean migrated) {
            this(text, from, stamped, migrated, false);
        }

        /** Whether writing the file again changes it from what is on disk: an older version, or no stamp yet. */
        public boolean rewrites() {
            return migrated || !stamped;
        }
    }

    private final int current;
    private final @Nullable String legacyKey;
    private final int legacyValue;
    private final List<Migration> steps;

    private Schema(int current, @Nullable String legacyKey, int legacyValue, List<Migration> steps) {
        this.current = current;
        this.legacyKey = legacyKey;
        this.legacyValue = legacyValue;
        this.steps = steps;
    }

    /** A kind without a legacy field. */
    public static Schema of(int current, Migration... steps) {
        return new Schema(current, null, 0, sorted(current, steps));
    }

    /**
     * A kind whose files carried {@code legacyKey} before {@code version}: its value is read as the version when {@code version} is
     * missing, and {@code legacyValue} is written next to {@code version} from now on (the last value an older jar understands).
     */
    public static Schema withLegacy(int current, String legacyKey, int legacyValue, Migration... steps) {
        return new Schema(current, legacyKey, legacyValue, sorted(current, steps));
    }

    private static List<Migration> sorted(int current, Migration[] steps) {
        List<Migration> all = new ArrayList<>(List.of(steps));
        all.sort(Comparator.comparingInt(Migration::from));
        for (Migration m : all)
            if (m.to() > current) throw new IllegalArgumentException("a migration past the current version");
        for (int i = 1; i < all.size(); i++)
            if (all.get(i).from() == all.get(i - 1).from())
                throw new IllegalArgumentException("two steps from one version");
        return List.copyOf(all);
    }

    public int current() {
        return current;
    }

    public List<Migration> steps() {
        return steps;
    }

    /** The legacy field's name, or null. */
    public @Nullable String legacyKey() {
        return legacyKey;
    }

    /** A new object holding what every file of this kind starts with: {@code version}, then the legacy field if there is one. */
    public JsonObject header() {
        JsonObject o = new JsonObject();
        o.addProperty(KEY, current);
        if (legacyKey != null) o.addProperty(legacyKey, legacyValue);
        return o;
    }

    /** The version an object says: {@code version}, else the legacy field, else 0. */
    public int versionOf(JsonObject o) {
        if (hasInt(o, KEY)) return o.get(KEY).getAsInt();
        if (legacyKey != null && hasInt(o, legacyKey)) return o.get(legacyKey).getAsInt();
        return 0;
    }

    /**
     * The version a file's raw text claims even when the text is not a JSON this jar can parse as a whole (cut off, or with syntax added
     * by a newer jar): the parsed object's version, else the {@code version} or legacy number that is the first member of the object
     * (where every file writes them). 0 when none is found.
     */
    public int claimedVersion(String text) {
        try {
            var root = JsonParser.parseString(text);
            if (root.isJsonObject()) return versionOf(root.getAsJsonObject());
        } catch (RuntimeException notJson) {
            // fall through to the first member
        }
        String key = legacyKey == null ? KEY : "(?:" + KEY + "|" + java.util.regex.Pattern.quote(legacyKey) + ")";
        var m = java.util.regex.Pattern.compile("\\A\\s*\\{\\s*\"" + key + "\"\\s*:\\s*(\\d{1,9})")
                .matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static boolean hasInt(JsonObject o, String key) {
        try {
            if (!o.has(key) || !o.get(key).isJsonPrimitive()) return false;
            o.get(key).getAsInt();
            return true;
        } catch (RuntimeException notANumber) {
            return false;
        }
    }

    /**
     * Brings the text of a file to the current version, in memory. Text that is not a JSON object is returned as it is (the
     * parser of the kind decides what that means), so is a file at or past the current version; a newer one is noted once.
     */
    public Upgraded upgrade(String text) {
        JsonObject o;
        try {
            var root = JsonParser.parseString(text);
            if (!root.isJsonObject()) return new Upgraded(text, current, true, false);
            o = root.getAsJsonObject();
        } catch (RuntimeException notJson) {
            return new Upgraded(text, current, true, false);
        }
        boolean stamped = hasInt(o, KEY);
        int from = versionOf(o);
        if (from > current) {
            Failures.note("A file of version " + from + " was written by a newer DRT Companion (this one reads up to "
                    + current + "); it is read as it is");
            return new Upgraded(text, from, true, false, true);
        }
        if (from == current) return new Upgraded(text, from, stamped, false);
        int v = from;
        boolean applied = false;
        while (v < current) {
            Migration m = stepFrom(v);
            if (m == null) {
                v++;
                continue;
            }
            o = m.step().apply(o);
            v = m.to();
            applied = true;
        }
        if (!applied) return new Upgraded(text, from, stamped, true); // same content, only the stamp is new
        o.addProperty(KEY, current);
        return new Upgraded(o.toString(), from, stamped, true);
    }

    private @Nullable Migration stepFrom(int v) {
        for (Migration m : steps) if (m.from() == v) return m;
        return null;
    }
}
