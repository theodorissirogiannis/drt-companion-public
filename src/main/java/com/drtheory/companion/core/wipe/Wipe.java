package com.drtheory.companion.core.wipe;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One wipe the player entered: a cut-off date and a name. It covers the rows dated before its date, back to the previous wipe's date
 * ({@link Wipes#range}); rows on or after the newest wipe's date are the current data. {@code archived} is set while its rows live in
 * {@code archive/<id>/}.
 *
 * @param id the folder name under {@code archive/}: {@code w<yyyyMMdd>}, with {@code -2}, {@code -3}... when the date is taken
 */
public record Wipe(
        String id, LocalDate date, String name, @Nullable Archived archived) {

    /**
     * What was moved out: when, the span that was moved ({@code from} inclusive, {@code to} exclusive, epoch ms; {@code to} is the wipe's
     * cut-off, {@code from} the previous wipe's date or {@link #NO_BOUND} for the first wipe) and how many rows of each file.
     */
    public record Archived(long at, long from, long to, Map<String, Integer> counts) {
        /** {@code from} of a span that reaches back to the oldest row. */
        public static final long NO_BOUND = Long.MIN_VALUE;

        public Archived {
            counts = Map.copyOf(counts);
        }

        public int total() {
            int n = 0;
            for (int c : counts.values()) n += c;
            return n;
        }

        public int count(String file) {
            return counts.getOrDefault(file, 0);
        }
    }

    public boolean isArchived() {
        return archived != null;
    }

    /** The cut-off: the first millisecond of the wipe's date in {@code zone}. */
    public long from(ZoneId zone) {
        return date.atStartOfDay(zone).toInstant().toEpochMilli();
    }
}
