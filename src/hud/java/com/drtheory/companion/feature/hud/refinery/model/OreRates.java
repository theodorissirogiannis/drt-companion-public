package com.drtheory.companion.feature.hud.refinery.model;

import com.drtheory.companion.core.config.StateFile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The refinery's stored ore per ore type and when it will be smelted.
 *
 * <p><b>The model</b> (from recorded refinery screens): the upgrade "Ore processing speed" shows the length of one cycle in
 * seconds ("Ore processing speed: 150+"); each cycle takes 3 ore of every stored type, all types in parallel, so the counts drop in steps
 * of 3. A type with {@code c} ore is done after {@code ceil(c / 3)} cycles. The cycle length is read from the screen, never assumed.
 *
 * <p><b>The phase.</b> The cycle clock does not start at the deposit, so the first boundary after a snapshot is unknown within one cycle:
 * without more, the time left is the upper bound {@code ceil(c / 3) * cycle}. A <i>series</i> (the snapshots of one ore since the last
 * deposit, withdrawal or click on the screen) narrows the phase: a count seen {@code m} cycles below the first one says boundary
 * {@code m} was passed by the time it was first seen and boundary {@code m + 1} not while it was last seen. The phase is the interval
 * left by all snapshots; the estimate is the middle of it. A series whose snapshots contradict each other (a drop that is not a whole
 * number of cycles, or no phase fits: ore taken by someone unseen) is dropped.
 *
 * <p>Keys: {@code cycle} (seconds, from the screen). Per ore ({@code ore.<Name>.}): {@code n}, {@code max}, {@code at} (the last
 * snapshot, ms), {@code series} ("n0|cycleSec|k:first:last,..."), {@code end} (ms, when the last count is estimated to be smelted) and
 * {@code exact} (1 when the phase narrowed it).
 */
public final class OreRates {

    /** Ore taken by each cycle, of each type. */
    public static final int PER_CYCLE = 3;

    /** Snapshots further apart than this are not one series (other players may have taken ore meanwhile). */
    public static final long MAX_GAP_MS = 30 * 60_000L;

    /**
     * How long a full store takes to smelt: {@code ceil(capacity / 3)} cycles. The capacity ("Max ore storage", the denominator of
     * "Ore Stored") and the cycle ("Ore processing speed") are two separate upgrades with their own levels.
     */
    public static long fullStackMs(int capacity, int cycleSeconds) {
        return (long) ((capacity + PER_CYCLE - 1) / PER_CYCLE) * cycleSeconds * 1000L;
    }

    /** One ore for the HUD. {@code endAt} is 0 when no cycle length is known. */
    public record Row(String ore, int stored, int max, long seenAt, long endAt, long cycleMs, boolean narrowed) {

        public boolean timed() {
            return endAt > 0 && cycleMs > 0;
        }

        /** The ore the refinery cannot smelt (fewer than 3 are left): it stays when the last full cycle is done. */
        public int remainder() {
            return stored % PER_CYCLE;
        }

        /** The ore left at {@code now}: whole cycles still to come, 3 each, plus the remainder; never more than was stored. */
        public int left(long now) {
            if (!timed()) return stored;
            if (now >= endAt) return remainder();
            long boundaries = (endAt - now) / cycleMs + 1;
            return (int) Math.min(stored, remainder() + boundaries * PER_CYCLE);
        }

        /** Whether a cycle is still to run: at least 3 ore left to smelt. */
        public boolean smelting(long now) {
            return stored >= PER_CYCLE && left(now) >= PER_CYCLE;
        }

        /** Milliseconds until the ore is smelted, -1 without a cycle length. */
        public long msLeft(long now) {
            return timed() ? Math.max(0, endAt - now) : -1;
        }
    }

    /** The phase: the first cycle boundary after the series' first snapshot lies in {@code (lo, hi]} (ms). */
    public record Phase(double lo, double hi) {
        public boolean contradictory() {
            return lo >= hi;
        }

        public double middle() {
            return (lo + hi) / 2;
        }
    }

    /** One count seen: whole cycles since the series' first count, first and last time it was the count. */
    record Point(int m, long first, long last) {}

    /** The snapshots of one ore since the series' start; the cycle length (ms) is fixed for the series. */
    record Series(int n0, long cycleMs, List<Point> points) {

        String encode() {
            StringBuilder b =
                    new StringBuilder().append(n0).append('|').append(cycleMs).append('|');
            for (int i = 0; i < points.size(); i++) {
                Point p = points.get(i);
                if (i > 0) b.append(',');
                b.append(p.m()).append(':').append(p.first()).append(':').append(p.last());
            }
            return b.toString();
        }

        static Series decode(String s) {
            try {
                String[] a = s.split("\\|", -1);
                List<Point> pts = new ArrayList<>();
                if (!a[2].isEmpty())
                    for (String p : a[2].split(",")) {
                        String[] f = p.split(":");
                        pts.add(new Point(Integer.parseInt(f[0]), Long.parseLong(f[1]), Long.parseLong(f[2])));
                    }
                return pts.isEmpty() ? null : new Series(Integer.parseInt(a[0]), Long.parseLong(a[1]), pts);
            } catch (RuntimeException e) {
                return null;
            }
        }

        long start() {
            return points.get(0).first();
        }

        Phase phase() {
            double lo = Double.NEGATIVE_INFINITY, hi = start() + (double) cycleMs;
            for (Point p : points) {
                // boundary m (0-based: boundary 0 is the first after the start) has passed once the count m cycles
                // lower is seen
                lo = Math.max(lo, p.last() - (double) p.m() * cycleMs);
                if (p.m() >= 1) hi = Math.min(hi, p.first() - (p.m() - 1.0) * cycleMs);
            }
            lo = Math.max(lo, start()); // the first boundary is after the start
            return new Phase(lo, hi);
        }
    }

    private final StateFile state;

    public OreRates(StateFile state) {
        this.state = state;
    }

    private static String key(String ore, String field) {
        return "ore." + ore + "." + field;
    }

    private long getLong(String ore, String field, long def) {
        try {
            return Long.parseLong(state.getString(key(ore, field), ""));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** The seconds of one cycle the screen shows ("Ore processing speed: 150+"). */
    public void cycleSeconds(int seconds) {
        if (seconds > 0) state.setInt("cycle", seconds);
    }

    /** The cycle length in seconds (0 when never seen). */
    public int cycleSeconds() {
        return state.getInt("cycle", 0);
    }

    /** A withdrawal line, another player's deposit, or a click on the screen: the count may change for another reason than smelting. */
    public void touch(String ore) {
        state.setString(key(ore, "series"), "");
    }

    /** {@link #touch} for every ore (a click on the screen: which ore it was is not known). */
    public void touchAll() {
        for (String ore : knownOres()) touch(ore);
    }

    private Series series(String ore) {
        String t = state.getString(key(ore, "series"), "");
        return t.isEmpty() ? null : Series.decode(t);
    }

    /** A snapshot of one ore's row. */
    public void observe(String ore, int stored, int max, long now) {
        long cycleMs = cycleSeconds() * 1000L;
        Series s = series(ore);
        long seen = getLong(ore, "at", -1);
        if (s != null && (s.cycleMs() != cycleMs || now - seen > MAX_GAP_MS || !extend(s, stored, now))) s = null;
        if (s == null && cycleMs > 0 && stored > 0)
            s = new Series(stored, cycleMs, new ArrayList<>(List.of(new Point(0, now, now))));
        if (s != null && stored > 0) {
            if (s.phase().contradictory())
                s = new Series(stored, cycleMs, new ArrayList<>(List.of(new Point(0, now, now))));
            state.setString(key(ore, "series"), s.encode());
        } else state.setString(key(ore, "series"), "");
        state.setString(key(ore, "at"), Long.toString(now));
        state.setInt(key(ore, "n"), stored);
        state.setInt(key(ore, "max"), max);
        estimate(ore, s, stored, now, cycleMs);
    }

    /** Adds the snapshot to the series; false when it does not belong to it (ore added, or not a whole number of cycles). */
    private static boolean extend(Series s, int stored, long now) {
        Point last = s.points().get(s.points().size() - 1);
        int drop = s.n0() - stored;
        if (stored <= 0) return true; // empty: nothing to add
        if (drop < 0 || drop % PER_CYCLE != 0) return false;
        int m = drop / PER_CYCLE;
        if (m == last.m()) s.points().set(s.points().size() - 1, new Point(m, last.first(), now));
        else if (m > last.m()) s.points().add(new Point(m, now, now));
        else return false;
        return true;
    }

    private void estimate(String ore, Series s, int stored, long now, long cycleMs) {
        if (cycleMs <= 0 || stored < PER_CYCLE) {
            state.setString(key(ore, "end"), "");
            return;
        }
        // The series' first count n0 takes floor(n0 / 3) cycles: the last full one ends at boundary floor(n0 / 3) - 1
        // (0-based, after the series' start); a remainder of 1 or 2 is never smelted.
        Phase p = s.phase();
        long cycles = s.n0() / PER_CYCLE;
        if (cycles < 1) {
            state.setString(key(ore, "end"), "");
            return;
        }
        boolean narrowed = p.hi() - p.lo() < s.cycleMs() * 0.99 && s.points().size() > 1;
        double firstBoundary = narrowed ? p.middle() : p.hi();
        long end = Math.round(firstBoundary + (cycles - 1) * (double) cycleMs);
        state.setString(key(ore, "end"), Long.toString(end));
        state.setInt(key(ore, "exact"), narrowed ? 1 : 0);
    }

    /** The phase interval of the running series of an ore, or null. */
    public Phase phase(String ore) {
        Series s = series(ore);
        return s == null ? null : s.phase();
    }

    private List<String> knownOres() {
        List<String> out = new ArrayList<>();
        for (String k : state.strings().keySet())
            if (k.startsWith("ore.") && k.endsWith(".n")) out.add(k.substring(4, k.length() - 2));
        return out;
    }

    /** The ores seen, with count and the estimate. */
    public List<Row> rows() {
        List<Row> out = new ArrayList<>();
        long cycleMs = cycleSeconds() * 1000L;
        for (String ore : knownOres())
            out.add(new Row(
                    ore,
                    state.getInt(key(ore, "n"), 0),
                    state.getInt(key(ore, "max"), 0),
                    getLong(ore, "at", 0),
                    getLong(ore, "end", 0),
                    cycleMs,
                    state.getInt(key(ore, "exact"), 0) == 1));
        out.sort(Comparator.comparing(r -> r.ore().toLowerCase(Locale.ROOT)));
        return out;
    }
}
