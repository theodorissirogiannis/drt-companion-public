package com.drtheory.companion.platform.session;

/**
 * The dungeon name chat gave ("[Dungeon] You have entered Bandit Trove."), kept for the map: chat names the dungeon a
 * moment before the client sees the new dimension. Written by the dungeon tracker, read by the map. Not reset on
 * disconnect (the dimension-entry time check keeps an earlier run's name out).
 */
public final class DungeonHint {

    /** Chat may name the dungeon this long before the client sees the new dimension. */
    private static final long CHAT_LEAD_MS = 5000L;

    private static volatile String chatDungeon;
    private static volatile long chatDungeonAt;

    /** Records the name chat gave (blank clears it) at the current time; called by the dungeon tracker. */
    public static void setChatDungeon(String name) {
        setChatDungeon(name, System.currentTimeMillis());
    }

    static void setChatDungeon(String name, long atMs) {
        chatDungeon = name == null || name.isBlank() ? null : name.trim();
        chatDungeonAt = atMs;
    }

    /** The chat name when it was given for the dimension entered at {@code dimSinceMs} (not an earlier run's name), else null. */
    public static String chatDungeon(long dimSinceMs) {
        return chatDungeon != null && chatDungeonAt >= dimSinceMs - CHAT_LEAD_MS ? chatDungeon : null;
    }

    private DungeonHint() {}
}
