package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import java.util.List;

/**
 * The chain of {@link RowUpcaster}s of one kind of JSONL row: {@code steps.get(i)} brings version {@code first + i} to {@code first + i + 1},
 * so a row at version {@code v} goes through the steps from {@code v} to {@code current} and is stamped with {@code current}. The version
 * is the row's own number under {@code key} ({@code schema} of a capture row, {@code v} of a player log); a row without one is at
 * {@code missing}. A row above {@code current} (written by a newer jar) is returned as it is.
 */
public final class RowUpcasters {

    private final String key;
    private final int current;
    private final int first;
    private final int missing;
    private final List<RowUpcaster> steps;

    public RowUpcasters(String key, int current, int first, int missing, List<RowUpcaster> steps) {
        if (first + steps.size() != current)
            throw new IllegalArgumentException("steps from " + first + " must end at " + current);
        this.key = key;
        this.current = current;
        this.first = first;
        this.missing = missing;
        this.steps = List.copyOf(steps);
    }

    public int current() {
        return current;
    }

    /** The version the row says; {@code missing} when it has none (or not a number). */
    public int versionOf(JsonObject row) {
        try {
            if (row.has(key) && row.get(key).isJsonPrimitive())
                return row.get(key).getAsInt();
        } catch (RuntimeException notANumber) {
            // no usable version
        }
        return missing;
    }

    /** The row in the current version (the same object, changed in place), or as it is when it is newer or has no steps to take. */
    public JsonObject current(JsonObject row) {
        int v = versionOf(row);
        if (v >= current) return row;
        JsonObject out = row;
        for (int i = Math.max(v, first) - first; i < steps.size(); i++)
            out = steps.get(i).upcast(out);
        out.addProperty(key, current);
        return out;
    }
}
