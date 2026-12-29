package com.drtheory.companion.core.io;

import java.io.File;
import java.util.function.Supplier;

/**
 * A JSON-lines log split per run: rows go to {@code runs/<runId>/<name>} while a run is active, otherwise to
 * {@code outside-runs/<yyyy-MM-dd>/<name>}. Each run's files can then be sized and deleted on their own (Run history).
 * The target is re-resolved on every write, so a run starting / ending switches files immediately.
 */
public final class RoutedWriter {

    private final String name;
    private final Supplier<File> dirOf;
    private final boolean itemRefs;
    private File dir;
    private JsonlWriter cur;

    /**
     * @param name file name relative to the run folder, e.g. "items.jsonl" or "debug/entities.jsonl"
     * @param dirOf the folder rows go to right now (the active run's, else the day's); null from the supplier drops the row
     */
    public RoutedWriter(String name, Supplier<File> dirOf) {
        this(name, dirOf, false);
    }

    /** With {@code itemRefs}, each file stores an item once and refers to it afterwards ({@link ItemRefs}). */
    public RoutedWriter(String name, Supplier<File> dirOf, boolean itemRefs) {
        this.name = name;
        this.dirOf = dirOf;
        this.itemRefs = itemRefs;
    }

    /** A writer that drops every row: what stands in for a log before the data folder is known. */
    public static RoutedWriter discarding() {
        return new RoutedWriter("", null);
    }

    public synchronized void write(String json) {
        if (dirOf == null) return;
        File d = dirOf.get();
        if (d == null) return;
        if (cur == null || !d.equals(dir)) {
            if (cur != null) cur.close();
            File f = new File(d, name);
            f.getParentFile().mkdirs();
            cur = new JsonlWriter(f, itemRefs);
            dir = d;
        }
        cur.write(json);
    }

    public synchronized void flush() {
        if (cur != null) cur.flush();
    }

    /** Close the open file if it lives in {@code d} (before that folder is deleted). */
    public synchronized void releaseIfIn(File d) {
        if (cur != null && dir != null && dir.equals(d)) {
            cur.close();
            cur = null;
            dir = null;
        }
    }
}
