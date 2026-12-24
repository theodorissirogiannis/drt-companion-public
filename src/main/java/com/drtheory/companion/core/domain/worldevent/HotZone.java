package com.drtheory.companion.core.domain.worldevent;

import com.drtheory.companion.core.domain.Aliases;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The server's hot-zone event: the tab-list header names it ("Hot Zone: Frozen North 23m", also in seconds near its end:
 * "Hot Zone: Avalon 40s"). While it runs, mobs of that region that spawn as elites are ordinary mobs made elite by the event, so they
 * do not count as elites: {@link LiveEntities} clears the elite flag of live mobs while {@link #appliesTo} says the player is in the region
 * (the glow goes, the spawn areas record plain mobs). This is the small tracker: region, the absolute time the event ends (an
 * {@link EventTimer}: every reading of the time left moves it, it is dropped once it has passed, and it is cleared after a world change
 * unless a fresh reading follows), parse of the header text and the debug row when it changes. The parse and the state rules are pure.
 */
public final class HotZone {

    /** A parsed header: the region and the time left in seconds. */
    public record Reading(String region, long seconds) {}

    private static final EventTimer TIMER = new EventTimer();

    /** "Hot Zone: Frozen North 23m" (colour codes and private-use glyphs around it are ignored, as is a following run-together line), or null when the text is no hot-zone line. */
    public static Reading parse(String text) {
        String[] l = EventText.labelled(text, "Hot Zone");
        if (l == null || !knownRegion(l[0])) return null;
        return new Reading(l[0], Long.parseLong(l[1]));
    }

    private static volatile Set<String> known;

    private static final Supplier<Collection<String>> NO_NAMES = List::of;

    private static volatile Supplier<Collection<String>> regionNames = NO_NAMES;

    /** Where the region names come from (the bundled region data); the composition root sets it. Without any, every name passes. */
    public static void regionNames(Supplier<Collection<String>> source) {
        regionNames = source;
        known = null;
    }

    /** Whether a region-name source was set (the wiring test). */
    public static boolean hasRegionNames() {
        return regionNames != NO_NAMES;
    }

    /** Whether the name is a region of the bundled region data (the tab's "Cyrene" for "Plains of Cyrene" included). Without the data every name passes. */
    static boolean knownRegion(String name) {
        Set<String> k = known;
        if (k == null) {
            k = new HashSet<>();
            for (String r : regionNames.get()) k.add(norm(r));
            known = k;
        }
        return k.isEmpty() || k.contains(norm(name));
    }

    /**
     * Feeds one look at the tab-list header: the hot-zone line it holds, or null when there is none (that ends the event). Returns whether
     * the state changed (a new region, or the event ended) so the caller can log it.
     */
    public static boolean seen(Reading r, long now) {
        if (r == null) return TIMER.clear();
        return TIMER.reading(r.region(), r.seconds(), false, now);
    }

    /** The objectives panel's "Hot Zone, 23m 10s, Frozen North" entry (exact seconds). Returns whether the region changed. */
    public static boolean seenPanel(String region, long seconds, long now) {
        return TIMER.reading(region, seconds, true, now);
    }

    /** The server or world changed: the event is cleared unless a fresh reading arrives shortly. */
    public static void worldChanged(long now) {
        TIMER.worldChanged(now);
    }

    /** The region of the running hot zone, or null (also once its end time has passed). */
    public static String region(long now) {
        return TIMER.place(now);
    }

    /** Minutes left (rounded up), or 0 when none. */
    public static long minutesLeft(long now) {
        return (TIMER.secondsLeft(now) + 59L) / 60L;
    }

    /** Seconds left (rounded up), or 0 when none. */
    public static long secondsLeft(long now) {
        return TIMER.secondsLeft(now);
    }

    /** Whether a hot zone runs and the player's region (the region tab's, else the region outline's) is its region: elites there are not elites. */
    public static boolean appliesTo(String playerRegion, long now) {
        String hot = region(now);
        return hot != null && sameRegion(hot, playerRegion);
    }

    /** Region names compare ignoring case and a trailing " (...)", and "Plains of Cyrene" (the region data) equals "Cyrene" (the region tab). */
    public static boolean sameRegion(String a, String b) {
        return a != null && b != null && norm(a).equals(norm(b));
    }

    private static String norm(String s) {
        int p = s.indexOf(" (");
        return Aliases.regionTabName((p >= 0 ? s.substring(0, p) : s).trim()).toLowerCase(Locale.ROOT);
    }

    /** Forgets the event (tests, disconnect). */
    public static void reset() {
        TIMER.clear();
    }

    private HotZone() {}
}
