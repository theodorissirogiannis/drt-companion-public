package com.drtheory.companion.core.io;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Append-only JSON-lines writer, UTF-8 (item names/lore carry § codes and unicode glyphs). Rows are collected whole and written to
 * the file in one call under the file's lock ({@link Jsonl#lockFor}), so two writers on one file never split a row; a file that
 * ends without a newline (a line cut off by a crash) gets a line separator when it is opened; rows end in the system's line separator, as before. A failure is logged once for the file
 * ({@link Failures#io}); on a full disk the rows are dropped until capture is switched on again.
 */
public final class JsonlWriter {

    /** The buffer is written out before it would pass this many bytes. */
    private static final int LIMIT = 8192;

    private final Path path;
    private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
    private boolean open;
    private final ItemRefs.Seen seen;

    public JsonlWriter(File file) {
        this(file, false);
    }

    /** With {@code itemRefs}, an item this writer wrote before is written as a reference ({@link ItemRefs}). */
    public JsonlWriter(File file, boolean itemRefs) {
        this.seen = itemRefs ? new ItemRefs.Seen() : null;
        this.path = file.toPath();
        synchronized (Jsonl.lockFor(path)) {
            try {
                Jsonl.appendBytes(path, new byte[0]); // creates the file, ends a cut-off last line
                open = true;
            } catch (IOException e) {
                Failures.io(path, e);
            }
        }
    }

    public synchronized void write(String json) {
        if (!open || Failures.paused()) return;
        if (seen != null) json = ItemRefs.compact(json, seen);
        byte[] row = (json + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
        if (buf.size() + row.length > LIMIT) flush();
        buf.write(row, 0, row.length);
        if (buf.size() >= LIMIT) flush();
    }

    public synchronized void close() {
        flush();
        open = false;
    }

    public synchronized void flush() {
        if (!open || buf.size() == 0) return;
        byte[] rows = buf.toByteArray();
        buf.reset();
        synchronized (Jsonl.lockFor(path)) {
            try {
                Jsonl.appendBytes(path, rows);
            } catch (IOException e) {
                Failures.io(path, e);
            }
        }
    }
}
