package com.drtheory.companion.ui;

import java.util.List;
import java.util.function.Supplier;

/**
 * What a tab lets the player clean up: the data a {@link CleanUpScreen} shows and deletes. A feature implements it for its own files; the
 * screen is the same for Runs, Augments, Orbing, Shops (and Combat). Every method runs off the client thread.
 */
public interface CleanUpTarget {

    /** What is stored now: its size on disk, how many {@link #noun}s and the time of the oldest one (0 = unknown). */
    record Summary(long bytes, int count, long oldestMs) {}

    /** A further clean-up button of one feature (Runs: the logs outside the runs); {@code run} does it and returns a line saying what went. */
    record Extra(String label, String tip, Supplier<String> run) {}

    /** The window's title, e.g. "Clean up Augments". */
    String title();

    /** What one stored unit is called, plural: "runs", "rolls and runs", "items". */
    String noun();

    /** Reads the size on disk and the counts. */
    Summary summary();

    /** A line explaining what is kept whatever is chosen (the player's flags, markers, the archived wipes); empty for none. */
    default String keeps() {
        return "";
    }

    /** Deletes what is older than {@code cutoffMs} (epoch ms); returns how many {@link #noun}s went. */
    int deleteOlderThan(long cutoffMs);

    /** Deletes everything this target owns; returns how many {@link #noun}s went. */
    int deleteAll();

    /** More buttons, below "Delete all". */
    default List<Extra> extras() {
        return List.of();
    }

    /** The time before which {@code days} days back from {@code now} lies. */
    static long cutoff(long now, int days) {
        return now - days * 86_400_000L;
    }
}
