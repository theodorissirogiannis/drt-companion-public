package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Clean-up of a {@code .jsonl} log whose rows carry their time in {@code t} (milliseconds): the augment, orbing, shop and trade logs. A row
 * that has no readable {@code t} (and a line that is not an object) is never removed by age, so a clean-up cannot lose what it cannot
 * date. The file is rewritten through {@link Jsonl#rewrite}, so no append is lost in between.
 */
public final class JsonlPrune {

    /** What a log holds: its size, its dated rows and the time of the oldest one (0 when no row has a time). */
    public record Summary(long bytes, int rows, long oldestMs) {}

    private static final String TIME = "t";

    /** The lines without the rows older than {@code cutoffMs}. */
    public static List<String> keepFrom(List<String> lines, long cutoffMs) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            long t = timeOf(line);
            if (t <= 0 || t >= cutoffMs) out.add(line);
        }
        return out;
    }

    /** Removes the rows older than {@code cutoffMs} from {@code file}; returns how many went. */
    public static int removeOlder(File file, long cutoffMs) {
        if (file == null) return 0;
        AtomicInteger gone = new AtomicInteger();
        Jsonl.rewrite(file, lines -> {
            List<String> kept = keepFrom(lines, cutoffMs);
            gone.set(lines.size() - kept.size());
            return kept;
        });
        return gone.get();
    }

    /** Removes every row of {@code file}; returns how many went. */
    public static int removeAll(File file) {
        if (file == null) return 0;
        AtomicInteger gone = new AtomicInteger();
        Jsonl.rewrite(file, lines -> {
            gone.set(lines.size());
            return new ArrayList<>();
        });
        return gone.get();
    }

    /** The size, row count and oldest row time of {@code file} (zeros when it is missing). */
    public static Summary summary(File file) {
        if (file == null || !file.isFile()) return new Summary(0, 0, 0);
        int[] rows = {0};
        long[] oldest = {0};
        Jsonl.each(file.toPath(), line -> {
            if (line.isBlank()) return;
            rows[0]++;
            long t = timeOf(line);
            if (t > 0 && (oldest[0] == 0 || t < oldest[0])) oldest[0] = t;
        });
        return new Summary(file.length(), rows[0], oldest[0]);
    }

    /** The time of a line's row, 0 when it has none (the line is parsed). */
    static long timeOf(String line) {
        JsonObject o = Jsonl.object(line);
        if (o == null || !o.has(TIME) || !o.get(TIME).isJsonPrimitive()) return 0;
        try {
            return o.get(TIME).getAsLong();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private JsonlPrune() {}
}
