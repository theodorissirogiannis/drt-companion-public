package com.drtheory.companion.core.chat;

import java.util.ArrayDeque;

/**
 * Ties an Item Find proc to the drop it gave. DR prints "Your Item Find resulted in a drop." a few milliseconds before the
 * "&lt;mob&gt; dropped: SHOW" line of the item, so each proc waits for the next announcement within {@link #WINDOW_MS}.
 */
public final class ItemFindLink {

    /** How long a proc waits for its drop announcement. */
    static final long WINDOW_MS = 3000L;

    private static final ArrayDeque<Long> PENDING = new ArrayDeque<>();

    private ItemFindLink() {}

    /** An Item Find proc line arrived at {@code now}. */
    public static void proc(long now) {
        PENDING.addLast(now);
        while (PENDING.size() > 16) PENDING.removeFirst();
    }

    /** A drop announcement with an item arrived: true when it is the drop of a waiting proc (the oldest one is used up). */
    public static boolean claim(long now) {
        while (!PENDING.isEmpty() && now - PENDING.peekFirst() > WINDOW_MS) PENDING.removeFirst();
        if (PENDING.isEmpty()) return false;
        PENDING.removeFirst();
        return true;
    }

    /** Forgets the waiting procs (a disconnect). */
    public static void reset() {
        PENDING.clear();
    }
}
