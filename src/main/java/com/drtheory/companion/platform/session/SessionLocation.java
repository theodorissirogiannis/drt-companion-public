package com.drtheory.companion.platform.session;

/**
 * Where DR's boss bars say the player is: the region tab (area, region, zone icon) and the same three read off the player's HP bar. The
 * HUD's boss-bar parse publishes both every client tick, so no HUD setting decides whether they are known.
 */
public final class SessionLocation {

    private SessionLocation() {}

    /** DR's region tab: the area and region it names ("Cyrene" and "Cyrene Plains") and its zone icon. */
    public record Tab(String area, String region, String zone) {}

    /** The location the player's HP bar carries (any part may be null). */
    public record PlayerBar(String area, String region, String zone) {}

    private static Tab tab;
    private static long tabAt;
    private static PlayerBar playerBar;
    private static long parsedAt;

    /**
     * One tick's reading. The tab replaces the last one (null = DR shows none) but {@code tabAt} only advances when a tab is present.
     *
     * @param tab the region tab, or null
     * @param bar the player bar's location, or null when no player bar was read
     * @param now the time of this parse
     */
    public static void publish(Tab tab, PlayerBar bar, long now) {
        SessionLocation.tab = tab;
        if (tab != null) tabAt = now;
        playerBar = bar;
        parsedAt = now;
    }

    /** DR's region tab as of the last tick, or null when DR shows none. */
    public static Tab tab() {
        return tab;
    }

    /** When {@link #tab} was last present (0 = never since the last reset). */
    public static long tabAt() {
        return tabAt;
    }

    /** The player bar's location from the last tick, or null (no player bar read, or none drawn). */
    public static PlayerBar playerBar() {
        return playerBar;
    }

    /** When the boss bars were last parsed (0 before the first tick); {@link #playerBar} is stale once this stops advancing. */
    public static long parsedAt() {
        return parsedAt;
    }

    /** On disconnect: forgets what was read. */
    public static void reset() {
        tab = null;
        tabAt = 0;
        playerBar = null;
        parsedAt = 0;
    }
}
