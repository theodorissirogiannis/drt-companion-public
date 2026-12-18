package com.drtheory.companion.core.io;

import java.io.File;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * The one load / save shape of a file that holds data the player made: {@link #load} reads and parses it (a missing file gives the
 * empty value; an unreadable one is kept as {@code .bad-<epoch>} by {@link AtomicFiles#load}); {@link #save} replaces it atomically on
 * the calling thread; {@link #saveAsync} takes what it needs from the value on the calling thread and writes on another one.
 *
 * <p>Everything a store differs in is a parameter: the codec ({@code parse}, and {@code capture}, which turns the value into the
 * text: its exact bytes), the empty value, what marks a value clean or dirty, a hook that runs after a load (migrations, the
 * {@code .bak} copy), and where async writes run. The store keeps no state of its own, so one can be made per file.
 *
 * <p>A value is marked clean when its text has been captured, so an edit made while the write runs stays dirty; a write that fails
 * marks it dirty again, so the next save retries.
 *
 * @param <T> the in-memory form of the file
 */
public final class JsonStore<T> {

    /** Where async writes run: a thread chosen by file, so two saves of one file never run out of order. */
    @FunctionalInterface
    public interface Async {
        Future<?> submit(File file, Runnable task);
    }

    /** How long {@link #await} waits for a write (exit, disconnect). */
    public static final long WAIT_SECONDS = 15;

    private final Function<String, T> parse;
    private final Function<T, Supplier<String>> capture;
    private final Supplier<T> empty;
    private Consumer<T> clean = v -> {};
    private Consumer<T> dirty = v -> {};
    private BiConsumer<T, File> afterLoad = (v, f) -> {};
    private @Nullable Schema schema;
    private Async async;
    private UnaryOperator<Runnable> around = r -> r;

    /**
     * @param parse reads the file's text; throws a {@link RuntimeException} when it is not what it should be
     * @param capture runs on the calling thread and returns what produces the text; a store that renders on the calling thread
     *     returns the finished text, a store that renders on the writer thread copies what it needs first
     * @param empty the value of a file that is missing or unreadable
     */
    public JsonStore(Function<String, T> parse, Function<T, Supplier<String>> capture, Supplier<T> empty) {
        this.parse = parse;
        this.capture = capture;
        this.empty = empty;
    }

    /** A store whose text is rendered at once, on the calling thread. */
    public static <T> JsonStore<T> of(Function<String, T> parse, Function<T, String> render, Supplier<T> empty) {
        return new JsonStore<>(
                parse,
                v -> {
                    String text = render.apply(v);
                    return () -> text;
                },
                empty);
    }

    /** How a value is marked saved, and marked unsaved again when a write fails. */
    public JsonStore<T> tracking(Consumer<T> clean, Consumer<T> dirty) {
        this.clean = clean;
        this.dirty = dirty;
        return this;
    }

    /** Runs after a successful parse, inside the guard: whatever it throws makes the file unreadable (kept as {@code .bad-<epoch>}). */
    public JsonStore<T> afterLoad(BiConsumer<T, File> hook) {
        this.afterLoad = hook;
        return this;
    }

    /**
     * The file's version and the steps from older ones (P-13): a load brings the text to the current version in memory before
     * {@code parse} sees it, and keeps the old file once as {@code <name>.v<N>.bak} when the next save will change it. Writing the
     * {@code version} is the job of {@code capture} ({@link Schema#header}).
     */
    public JsonStore<T> versioned(Schema schema) {
        this.schema = schema;
        return this;
    }

    /** Where {@link #saveAsync} writes, and what wraps the write (timing). */
    public JsonStore<T> async(Async where, UnaryOperator<Runnable> wrap) {
        this.async = where;
        this.around = wrap;
        return this;
    }

    public T load(File f) {
        return AtomicFiles.load(
                f,
                text -> {
                    Schema.Upgraded up = schema == null ? null : schema.upgrade(text);
                    T v;
                    try {
                        v = parse.apply(up == null ? text : up.text());
                        afterLoad.accept(v, f);
                    } catch (RuntimeException e) {
                        // a file of a newer version that this jar cannot parse is not damaged: keep it, never replace
                        // it with an empty one
                        int claimed = schema == null ? 0 : schema.claimedVersion(text);
                        if (claimed <= schema.current()) throw e;
                        AtomicFiles.freeze(f, claimed);
                        return empty.get();
                    }
                    if (up != null && up.newer()) AtomicFiles.freeze(f, up.from());
                    else if (up != null && up.rewrites()) AtomicFiles.keepVersionBackup(f, up.from());
                    return v;
                },
                empty);
    }

    /** Writes now, on this thread; the value is marked clean when the file was written. Returns whether it was. */
    public boolean save(File f, T value) {
        boolean ok = AtomicFiles.tryWrite(f, capture.apply(value).get());
        if (ok) clean.accept(value);
        return ok;
    }

    /** Captures now and writes on the store's writer thread; returns the task to wait on. */
    public Future<?> saveAsync(File f, T value) {
        Supplier<String> text = capture.apply(value);
        clean.accept(value);
        return async.submit(f, around.apply(() -> {
            boolean ok = false;
            try {
                ok = AtomicFiles.tryWrite(f, text.get());
            } finally {
                if (!ok) dirty.accept(value); // the next save retries
            }
        }));
    }

    /** Saves in the background and returns when the file is written (after any earlier background save of it). */
    public void saveAndWait(File f, T value) {
        await(saveAsync(f, value));
    }

    /** Waits (up to {@value #WAIT_SECONDS} s) for a submitted write. A failed one has marked its value dirty. */
    public static void await(Future<?> f) {
        try {
            f.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
            // a failed save is retried at the next change
        }
    }
}
