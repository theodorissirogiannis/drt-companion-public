package com.drtheory.companion.core.text;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Times for people to read, from stored epoch milliseconds, in the system zone and locale. A formatter is thread-safe, so these are shared
 * (a shared {@code SimpleDateFormat} is not). The text is for display and for folder and file names; it is never parsed back into a time.
 */
public final class Stamp {

    private static final DateTimeFormatter DATE_TIME = of("MMM d  HH:mm");
    private static final DateTimeFormatter TIME = of("HH:mm");
    private static final DateTimeFormatter FULL = of("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DAY = of("yyyy-MM-dd");
    private static final DateTimeFormatter RUN_ID = of("yyyyMMdd-HHmmss");

    private static DateTimeFormatter of(String pattern) {
        return DateTimeFormatter.ofPattern(pattern);
    }

    /** The time in the zone the system has now: the old shared {@code SimpleDateFormat}s read the default zone on each use, and so does this. */
    private static ZonedDateTime at(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
    }

    /** {@code Dec 4  13:05}. */
    public static String dateTime(long ms) {
        return DATE_TIME.format(at(ms));
    }

    /** {@code 13:05}. */
    public static String time(long ms) {
        return TIME.format(at(ms));
    }

    /** {@code 2026-12-04 13:05:09}. */
    public static String full(long ms) {
        return FULL.format(at(ms));
    }

    /** {@code 2026-12-04}. */
    public static String day(long ms) {
        return DAY.format(at(ms));
    }

    /** {@code 20261204-130509}. */
    public static String runId(long ms) {
        return RUN_ID.format(at(ms));
    }

    private Stamp() {}
}
