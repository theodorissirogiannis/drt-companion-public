package com.drtheory.companion.core.diag;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.Executor;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The launch's file in {@code core/diag/}: a resource line, then one JSON line per persisted event. Every write runs on the
 * executor, never on the calling thread. A file stops at 10 MB (then only errors), and a write failure ends the file for
 * this launch with one log line (it cannot report itself through {@code Failures}).
 */
final class DiagFile {

    /** The most bytes one file takes before only ERROR events are written. */
    static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion");
    private static final Gson GSON =
            new com.google.gson.GsonBuilder().disableHtmlEscaping().create();

    private final Path file;
    private final Executor io;
    private final Redactor redactor;
    private final Map<String, String> resource;
    // The fields below are touched on the executor thread only.
    private @Nullable BufferedWriter out;
    private long written;
    private boolean failed;

    DiagFile(Path dir, String launch, Executor io, Redactor redactor, Map<String, String> resource) {
        this.file = dir.resolve(launch + ".jsonl");
        this.io = io;
        this.redactor = redactor;
        this.resource = resource;
    }

    Path file() {
        return file;
    }

    /** Queues one event; returns at once. */
    void write(DiagEvent e) {
        io.execute(() -> append(e));
    }

    /** Queues the closing of the file after the pending lines. */
    void close() {
        io.execute(this::closeNow);
    }

    private void append(DiagEvent e) {
        if (failed) return;
        if (written >= MAX_BYTES && e.sev() != Severity.ERROR) return;
        try {
            BufferedWriter w = out;
            if (w == null) {
                Files.createDirectories(file.getParent());
                w = Files.newBufferedWriter(
                        file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                out = w;
                JsonObject head = new JsonObject();
                head.addProperty("v", DiagEvent.VERSION);
                head.addProperty("type", "resource");
                resource.forEach(head::addProperty);
                line(w, head);
            }
            line(w, e.toJson(redactor));
            w.flush();
        } catch (IOException | RuntimeException ex) {
            failed = true;
            LOG.warn("[DRT/core] The diagnostics file {} cannot be written: {}", file, ex.toString());
            closeNow();
        }
    }

    private void line(BufferedWriter w, JsonObject o) throws IOException {
        String s = GSON.toJson(o);
        w.write(s);
        w.newLine();
        written += s.length() + 1;
    }

    private void closeNow() {
        BufferedWriter w = out;
        out = null;
        if (w == null) return;
        try {
            w.close();
        } catch (IOException ex) {
            // the lines were flushed one by one
        }
    }
}
