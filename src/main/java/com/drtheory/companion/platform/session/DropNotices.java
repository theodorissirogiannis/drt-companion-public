package com.drtheory.companion.platform.session;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * The drop announcements still waiting for their pickup, keyed by the item's clean name. The chat feed announces a drop line
 * and keeps the {@link Notice}; the inventory claims the newest unclaimed notice of that name within {@link #WINDOW_MS} when the
 * item arrives, so the feed ticks the announced line instead of adding a pickup line. Client thread.
 */
public final class DropNotices {

    /** How long after its announcement a drop can still be claimed. */
    public static final long WINDOW_MS = 120_000L;

    private static final int MAX = 64;
    private static final ArrayDeque<Notice> NOTICES = new ArrayDeque<>();

    private DropNotices() {}

    /** One announced drop; {@link #claimed()} turns true once its pickup was claimed. */
    public static final class Notice {
        private final String key;
        private final long t;
        private boolean claimed;

        private Notice(String key, long t) {
            this.key = key;
            this.t = t;
        }

        /** Whether the pickup of this drop has been claimed. */
        public boolean claimed() {
            return claimed;
        }
    }

    /** A drop of {@code key} was announced at {@code t} (epoch ms): the handle the announcing line keeps. */
    public static Notice announce(String key, long t) {
        Notice n = new Notice(key, t);
        NOTICES.addLast(n);
        while (NOTICES.size() > MAX) NOTICES.removeFirst();
        return n;
    }

    /** Claims the pickup of {@code key} at {@code now}: true when it marked an announcement (the newest unclaimed one). */
    public static boolean claim(String key, long now) {
        Iterator<Notice> it = NOTICES.descendingIterator();
        while (it.hasNext()) {
            Notice n = it.next();
            if (now - n.t > WINDOW_MS) break;
            if (!n.claimed && n.key.equals(key)) {
                n.claimed = true;
                return true;
            }
        }
        return false;
    }

    /** {@link #claim(String, long)} at the current time. */
    public static boolean claim(String key) {
        return claim(key, System.currentTimeMillis());
    }

    /** On disconnect: the announcements of the world that was left are dropped. */
    public static void reset() {
        NOTICES.clear();
    }
}
