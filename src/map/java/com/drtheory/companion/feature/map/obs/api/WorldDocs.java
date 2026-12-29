package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * The per-world documents of {@link RegionPaintStore} and {@link RegionDevStore}: one value per world held for the session, read from its file
 * the first time, and saved on a daemon thread after {@value #DEBOUNCE_MS} ms without an edit ({@link #changed}) and at shutdown. The writer
 * serialises on its own thread (the render thread never writes), only when the value's version moved since the last save, and a failed write
 * leaves the world unsaved so the next edit or the shutdown saves it again.
 *
 * <p>{@code lock} is the owning store's class: its {@code synchronized} static methods and this class's own critical sections are one lock.
 *
 * @param <V> the document of one world; {@code version} says when it changed
 */
public final class WorldDocs<V> {

    public static final long DEBOUNCE_MS = 1500L;

    private final Object lock;
    private final String threadName;
    private final Function<String, File> file;
    private final ToIntFunction<V> version;
    private final Schema schema;
    private final BiFunction<String, V, String> render;
    private final Function<String, JsonStore<V>> store;
    private final Map<String, V> docs = new HashMap<>();
    private final Map<String, Integer> saved = new HashMap<>();
    /** Each world's file, resolved when the document was opened (the saver thread never reads the session's folder). */
    private final Map<String, File> files = new HashMap<>();

    private final Map<String, ScheduledFuture<?>> pending = new HashMap<>();
    private ScheduledExecutorService saver;

    /**
     * @param threadName names the saver ({@code drt-map-<name>-save}) and the shutdown hook ({@code drt-map-<name>-exit})
     * @param render the file's text for a world's document, run on the saver thread
     * @param parse the document of a file's text; a file that is not a JSON object is unreadable and kept as {@code .bad-<epoch>}
     * @param empty a world's document when there is no file
     */
    public WorldDocs(
            Object lock,
            String threadName,
            Function<String, File> file,
            Schema schema,
            ToIntFunction<V> version,
            BiFunction<String, V, String> render,
            Function<String, V> parse,
            Supplier<V> empty) {
        this.lock = lock;
        this.threadName = threadName;
        this.file = file;
        this.schema = schema;
        this.version = version;
        this.render = render;
        this.store = world -> JsonStore.of(
                        text -> {
                            if (!ObsFiles.isJsonObject(text)) throw new IllegalArgumentException("not a JSON object");
                            return parse.apply(text);
                        },
                        v -> render.apply(world, v),
                        empty)
                .versioned(schema);
    }

    /** The world's document if it is loaded, else null. */
    public V cached(String world) {
        return docs.get(world);
    }

    /** The document in a file (the world only matters to writes): empty when it is missing, or unreadable and then kept as {@code .bad-<epoch>}. */
    public V read(File f) {
        return store.apply(null).load(f);
    }

    /** Reads the world's file (an empty document when there is none), keeps the document and counts it as saved. */
    public V open(String world) {
        File f = file.apply(world);
        V v = read(f);
        docs.put(world, v);
        files.put(world, f);
        saved.put(world, version.applyAsInt(v));
        return v;
    }

    /** Counts the world as changed (data merged into it that its file does not have yet): the next save writes it. */
    public void markUnsaved(String world) {
        saved.put(world, -1);
    }

    /** Call after an edit: saves in the background once edits pause. */
    public void changed(String world) {
        if (!docs.containsKey(world)) return;
        if (saver == null) {
            saver = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "drt-map-" + threadName + "-save");
                t.setDaemon(true);
                return t;
            });
            Runtime.getRuntime().addShutdownHook(new Thread(this::saveAllNow, "drt-map-" + threadName + "-exit"));
        }
        ScheduledFuture<?> old = pending.get(world);
        if (old != null) old.cancel(false);
        pending.put(world, saver.schedule(() -> saveNow(world), DEBOUNCE_MS, TimeUnit.MILLISECONDS));
    }

    public void saveAllNow() {
        List<String> worlds;
        synchronized (lock) {
            worlds = List.copyOf(docs.keySet());
        }
        for (String w : worlds) saveNow(w);
    }

    /** Writes the file when the world changed since the last save. */
    public void saveNow(String world) {
        V v;
        int ver;
        synchronized (lock) {
            v = docs.get(world);
            if (v == null) return;
            ver = version.applyAsInt(v);
            if (saved.getOrDefault(world, -2) == ver) return;
        }
        File target;
        synchronized (lock) {
            target = files.get(world);
        }
        if (store.apply(world).save(target, v)) {
            synchronized (lock) {
                saved.put(world, ver);
            }
        }
    }
}
