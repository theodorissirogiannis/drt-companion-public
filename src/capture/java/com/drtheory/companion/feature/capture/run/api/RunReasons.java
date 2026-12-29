package com.drtheory.companion.feature.capture.run.api;

/** The start-reason prefixes of the runs the mod starts by itself, shared by the dungeon and conquest tracking. */
public final class RunReasons {

    /** Prefix of a dungeon's run ("dungeon: Name"). */
    public static final String DUNGEON_PREFIX = "dungeon: ";

    /** Prefix of a conquest's run ("conquest: Name"). */
    public static final String CONQUEST_PREFIX = "conquest: ";

    /** Start reason prefix of the runs the mod starts by itself when you leave a safe zone. */
    public static final String AUTO_PREFIX = "left_safe_zone";

    /** Whether a run was started by the mod, not by the player. A null / unknown reason counts as the player's. */
    public static boolean automatic(String startReason) {
        return startReason != null
                && (startReason.startsWith(AUTO_PREFIX)
                        || startReason.startsWith(DUNGEON_PREFIX)
                        || startReason.startsWith(CONQUEST_PREFIX));
    }

    private RunReasons() {}
}
