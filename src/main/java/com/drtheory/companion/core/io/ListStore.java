package com.drtheory.companion.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A small player-made list kept in one file, {@code {"version":N,"<key>":[...]}} (pretty printed, no trailing newline), and in memory for the
 * session: the shop flags, the shop markers, the protected items. The list is read on first use, replaced as a whole by {@link #commit} (which
 * bumps {@link #version} and writes the file on the calling thread), and never edited in place. {@code encode} / {@code decode} map one element
 * to and from its JSON; a {@code decode} that returns null skips the element, one that throws makes the file unreadable: with {@code keepPartial} the rows read before
 * it are kept and the file stays in place, copied to {@code .bak}; without it the list is empty and the file is moved to {@code .bad-<epoch>}. A missing folder ({@code file} returning null) means nothing is read or written.
 *
 * @param <T> one element of the list
 */
public final class ListStore<T> {

    private final JsonStore<List<T>> files;
    private final String key;
    private final Function<JsonElement, T> decode;
    private final boolean keepPartial;
    private final Supplier<File> file;
    private final Schema schema;
    private List<T> cache;
    private int version;

    /**
     * @param keepPartial what a row that throws means: true keeps the rows read before it (the file stays, and a copy is kept as {@code .bak}),
     *     false gives an empty list (the file is moved to {@code .bad-<epoch>})
     */
    public ListStore(
            String key,
            Function<T, JsonElement> encode,
            Function<JsonElement, T> decode,
            boolean keepPartial,
            Supplier<File> file) {
        this(key, Schema.of(1), encode, decode, keepPartial, file);
    }

    /** As above, with the file's version and its steps from older ones (see {@link Schema}). */
    public ListStore(
            String key,
            Schema schema,
            Function<T, JsonElement> encode,
            Function<JsonElement, T> decode,
            boolean keepPartial,
            Supplier<File> file) {
        this.schema = schema;
        this.key = key;
        this.decode = decode;
        this.keepPartial = keepPartial;
        this.file = file;
        this.files = JsonStore.of(
                text -> {
                    throw new UnsupportedOperationException("read goes through ListStore.read");
                },
                items -> {
                    JsonArray a = new JsonArray();
                    for (T item : items) a.add(encode.apply(item));
                    JsonObject o = schema.header();
                    o.add(key, a);
                    return Gsons.PRETTY.toJson(o);
                },
                ArrayList::new);
    }

    /** The list in a file; empty when there is none (or {@code f} is null), or when it is unreadable (then kept as {@code .bad-<epoch>}). */
    public List<T> read(File f) {
        List<T> out = new ArrayList<>();
        String text = f == null ? null : AtomicFiles.readText(f);
        if (text == null) return out;
        try {
            Schema.Upgraded up = schema.upgrade(text);
            JsonObject o = JsonParser.parseString(up.text()).getAsJsonObject();
            if (o.has(key))
                for (JsonElement e : o.getAsJsonArray(key)) {
                    T item = decode.apply(e);
                    if (item != null) out.add(item);
                }
            if (up.newer()) AtomicFiles.freeze(f, up.from());
            else if (up.rewrites()) AtomicFiles.keepVersionBackup(f, up.from());
        } catch (RuntimeException e) {
            int claimed = schema.claimedVersion(text);
            if (claimed > schema.current()) {
                AtomicFiles.freeze(f, claimed); // written by a newer jar: not damaged, kept as it is
                return out;
            }
            if (keepPartial) {
                // as before the rewrite: the file stays where it is (the good rows are read again next session) and a
                // copy is kept as
                // .bak, replaced each time, so a bad row never piles up copies; the next commit rewrites the file
                // without the bad row
                AtomicFiles.keepBackup(f);
                Failures.skipped(f.getAbsolutePath() + " has a row that cannot be read", e);
            } else {
                AtomicFiles.quarantine(f, e);
                out.clear();
            }
        }
        return out;
    }

    /** Writes the list to a file; a failure is left for the next change to retry. */
    public void write(File f, List<T> items) {
        files.save(f, items);
    }

    /** The session's list (an unmodifiable copy taken at the last {@link #commit}), read from the file the first time. */
    public synchronized List<T> items() {
        if (cache == null) cache = List.copyOf(read(file.get()));
        return cache;
    }

    /** Changes with every {@link #commit}. */
    public synchronized int version() {
        return version;
    }

    /** Makes the list the session's, counts the edit and writes the file. */
    public synchronized void commit(List<T> items) {
        cache = List.copyOf(items);
        version++;
        File f = file.get();
        if (f != null) write(f, items);
    }
}
