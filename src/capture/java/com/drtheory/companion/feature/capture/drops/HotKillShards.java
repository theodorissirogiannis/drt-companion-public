package com.drtheory.companion.feature.capture.drops;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Locale;

/**
 * Joins a "N portal shards fall from NAME." chat line to the kill of that mob, so the shards of hot-zone elite kills can be counted
 * apart. In the logs (130 shard lines over 90 runs; 128 with a kill row of the same name) the chat line comes 5 to 62 ms BEFORE the
 * kill row (the death is seen by the next tick scan), once 7 s after it (a named elite): so a line waits {@value #LEAD_MS} ms for
 * its kill, and a kill waits {@value #WINDOW_MS} ms for a line that is still to come.
 * <p>
 * Every elite kill of yours is recorded with whether it was a hot-zone elite ({@link com.drtheory.companion.feature.map.obs.HotZoneElites}),
 * so a line is claimed by the most recent unclaimed kill of its name within {@value #WINDOW_MS} ms, hot or not: shards of an ordinary
 * elite of the same name are not counted. Lines no kill claims (dungeon mount duplicates "from the dungeon, since...", rift
 * tears, kills of other players, loot slimes of another party) never count. Names compare without colour codes, case-insensitively.
 * Pure and single-threaded (the client thread).
 */
public final class HotKillShards {

    public static final long WINDOW_MS = 5000L, LEAD_MS = 3000L;
    private static final int MAX = 32;

    /** The instance the kill tracker and the chat handler share. */
    public static final HotKillShards SHARED = new HotKillShards();

    private static final class Kill {
        final String name;
        final boolean hot;
        final long t;
        boolean claimed;

        Kill(String name, boolean hot, long t) {
            this.name = name;
            this.hot = hot;
            this.t = t;
        }
    }

    private record Line(String name, long amount, long t) {}

    private final ArrayDeque<Kill> kills = new ArrayDeque<>();
    private final ArrayDeque<Line> lines = new ArrayDeque<>();

    /**
     * An elite kill of yours. Returns the shards of a shard line already waiting for it when the kill is a hot-zone elite (0 otherwise;
     * a waiting line is used up either way).
     */
    public long onKill(String name, boolean hot, long now) {
        String n = norm(name);
        prune(now);
        Kill k = new Kill(n, hot, now);
        for (Iterator<Line> it = lines.descendingIterator(); it.hasNext(); ) {
            Line l = it.next();
            if (l.name().equals(n) && now - l.t() <= LEAD_MS) {
                it.remove();
                k.claimed = true;
                return hot ? l.amount() : 0;
            }
        }
        kills.add(k);
        while (kills.size() > MAX) kills.removeFirst();
        return 0;
    }

    /** A shard line. Returns {@code amount} when it belongs to a hot-zone elite kill, else 0. */
    public long onShards(String from, long amount, long now) {
        String n = norm(from);
        prune(now);
        Kill best = null;
        for (Kill k : kills)
            if (!k.claimed && k.name.equals(n) && now - k.t <= WINDOW_MS)
                best = k; // oldest first: the last one is the most recent
        if (best == null) {
            lines.add(new Line(n, amount, now));
            while (lines.size() > MAX) lines.removeFirst();
            return 0;
        }
        best.claimed = true;
        return best.hot ? amount : 0;
    }

    /** The name without colour codes, trimmed, lower case. */
    static String norm(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            b.append(c);
        }
        return b.toString().trim().toLowerCase(Locale.ROOT);
    }

    private void prune(long now) {
        while (!kills.isEmpty() && now - kills.peekFirst().t > WINDOW_MS) kills.removeFirst();
        while (!lines.isEmpty() && now - lines.peekFirst().t > LEAD_MS) lines.removeFirst();
    }
}
