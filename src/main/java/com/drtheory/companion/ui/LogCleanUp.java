package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.JsonlPrune;
import java.io.File;
import java.util.List;
import java.util.function.Supplier;

/**
 * A {@link CleanUpTarget} for features whose history is one or more {@code .jsonl} logs with the time in each row's {@code t} (Augments,
 * Orbing, Combat): "older than" removes the dated rows before the cut-off, "all" empties the logs. The logs stay as files, so a writer that
 * has them open appends on as before.
 */
public final class LogCleanUp implements CleanUpTarget {

    private final String title, noun, keeps;
    private final Supplier<List<File>> files;
    private final Runnable after;

    /** {@code files} is asked at each call (the data folder can change); {@code after} runs once files changed (reload a cache). */
    public LogCleanUp(String title, String noun, String keeps, Supplier<List<File>> files, Runnable after) {
        this.title = title;
        this.noun = noun;
        this.keeps = keeps;
        this.files = files;
        this.after = after;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    public String noun() {
        return noun;
    }

    @Override
    public String keeps() {
        return keeps;
    }

    @Override
    public Summary summary() {
        long bytes = 0, oldest = 0;
        int rows = 0;
        for (File f : files.get()) {
            JsonlPrune.Summary s = JsonlPrune.summary(f);
            bytes += s.bytes();
            rows += s.rows();
            if (s.oldestMs() > 0 && (oldest == 0 || s.oldestMs() < oldest)) oldest = s.oldestMs();
        }
        return new Summary(bytes, rows, oldest);
    }

    @Override
    public int deleteOlderThan(long cutoffMs) {
        int n = 0;
        for (File f : files.get()) n += JsonlPrune.removeOlder(f, cutoffMs);
        after.run();
        return n;
    }

    @Override
    public int deleteAll() {
        int n = 0;
        for (File f : files.get()) n += JsonlPrune.removeAll(f);
        after.run();
        return n;
    }
}
