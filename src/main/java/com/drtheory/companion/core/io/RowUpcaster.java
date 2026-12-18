package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;

/**
 * One step of reading an old JSONL row: turns a row written at version {@code n} into the shape of version {@code n + 1}, in memory.
 * The file is never touched (P-14): capture rows are the event log, and player logs are only edited by their feature. A step changes
 * what a reader would otherwise have to know about the older shape and drops nothing it cannot map; a key it does not know stays.
 */
@FunctionalInterface
public interface RowUpcaster {
    /** The row in the next version; may change {@code row} in place, which the caller owns (a row just parsed from a line). */
    JsonObject upcast(JsonObject row);
}
