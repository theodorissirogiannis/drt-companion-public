package com.drtheory.companion.core.diag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import org.jspecify.annotations.Nullable;

/**
 * A lightweight profiler: per key (a piece of work, or one contribution of a module) the calls, the time spent, the
 * longest call and a coarse 95th percentile since the last window. Wrap work with
 * {@code long t = Perf.start(); ...; Perf.end(KEY, t);} (two {@code nanoTime} reads and a few atomic adds; no
 * allocation; thread-safe, so IO threads can report too). Keys are made once, by owner: {@link #key} for a module's own
 * work ({@code map/surface}, shown as {@code surface}) and {@link #contribution} for what the host times on its own
 * (ticks, HUD elements, input rows, fact subscribers).
 *
 * <p>{@link #sample} closes a window every {@value #REPORT_MS} ms while someone measures ({@link #measuring}); the last
 * window feeds the {@code perf} debug row ({@link #report}), the Diagnostics tab and the bug report ({@link #top}).
 * Minecraft's profiler zones come through {@link #zones}, set by the host, so this class names no Minecraft type.
 * Budgets are only reported next to the numbers, never enforced.
 */
public final class Perf {

    public static final long REPORT_MS = 10_000L;

    private static final int MAX_KEYS = 1024, MAX_COUNTERS = 64, BUCKETS = 26;

    /** A timed piece of work. */
    public static final class Key {
        private final int index;
        private final String id, label, zone, owner;
        private final boolean contribution;

        private Key(int index, String id, String label, String zone, String owner, boolean contribution) {
            this.index = index;
            this.id = id;
            this.label = label;
            this.zone = zone;
            this.owner = owner;
            this.contribution = contribution;
        }

        /** The full id ({@code map/surface}, {@code tick:chest-tracker}). */
        public String id() {
            return id;
        }

        /** The name shown and written ({@code surface}). */
        public String label() {
            return label;
        }

        /** The profiler zone ({@code drtcompanion:map/surface}). */
        public String zone() {
            return zone;
        }

        public String owner() {
            return owner;
        }

        /** Whether the host made it for a contribution (as against a module's own key). */
        public boolean contribution() {
            return contribution;
        }
    }

    /** A count reported next to the timings. */
    public static final class Counter {
        private final int index;
        private final String label;

        private Counter(int index, String label) {
            this.index = index;
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** The profiler of the running game (push / pop of a named section). */
    public interface Zones {
        void push(String name);

        void pop();
    }

    private static final ConcurrentHashMap<String, Key> BY_ID = new ConcurrentHashMap<>();
    private static final Key[] KEYS = new Key[MAX_KEYS];
    private static int keyCount;
    private static final ConcurrentHashMap<String, Counter> COUNTER_BY_LABEL = new ConcurrentHashMap<>();
    private static final Counter[] COUNTERS = new Counter[MAX_COUNTERS];
    private static int counterCount;

    private static final AtomicLongArray TOTAL = new AtomicLongArray(MAX_KEYS),
            CALLS = new AtomicLongArray(MAX_KEYS),
            MAX = new AtomicLongArray(MAX_KEYS),
            HIST = new AtomicLongArray(MAX_KEYS * BUCKETS),
            COUNTS = new AtomicLongArray(MAX_COUNTERS);
    private static final AtomicLong WINDOW_START = new AtomicLong();
    private static volatile @Nullable Zones zones;
    private static volatile boolean measuring;
    private static volatile Window last = new Window(0, 0, List.of(), List.of());

    /** One key's numbers of a window; {@code p95Ms} is the upper edge of the power-of-two bucket (at most the max). */
    public record Row(Key key, long calls, double totalMs, double maxMs, double p95Ms) {
        public double avgMs() {
            return calls == 0 ? 0 : totalMs / calls;
        }

        public double msPerSec(long windowMs) {
            return windowMs <= 0 ? 0 : totalMs * 1000.0 / windowMs;
        }
    }

    /** A counter's value in a window. */
    public record CountRow(Counter counter, long n) {}

    /** The numbers of one window; {@code seq} counts the windows sampled. */
    public record Window(long seq, long windowMs, List<Row> rows, List<CountRow> counts) {}

    private Perf() {}

    /** The key {@code owner/name}, shown as {@code name}; the same key for the same pair. */
    public static Key key(String owner, String name) {
        return make(owner + "/" + name, name, "drtcompanion:" + owner + "/" + name, owner, false);
    }

    /** The key of a full id such as {@code map/surface} ({@code owner/name}; a plain name is its own owner). */
    public static Key keyById(String id) {
        Key k = BY_ID.get(id);
        if (k != null) return k;
        int slash = id.indexOf('/');
        return slash < 0 ? key(id, id) : key(id.substring(0, slash), id.substring(slash + 1));
    }

    /**
     * The key of one contribution, shown as {@code kind:id}: {@code kind} is tick, hud, input or fact; {@code id} may
     * name the type ({@code Thing/row}). The zone is {@code drtcompanion:<owner>/<id>}.
     */
    public static Key contribution(String kind, String owner, String id) {
        return make(kind + ":" + owner + "/" + id, kind + ":" + id, "drtcompanion:" + owner + "/" + id, owner, true);
    }

    private static synchronized Key make(String id, String label, String zone, String owner, boolean contribution) {
        Key k = BY_ID.get(id);
        if (k != null) return k;
        if (keyCount == MAX_KEYS) return KEYS[MAX_KEYS - 1];
        k = new Key(keyCount, id, label, zone, owner, contribution);
        KEYS[keyCount++] = k;
        BY_ID.put(id, k);
        return k;
    }

    /** The counter {@code label} (always written in the row, 0 when idle). */
    public static synchronized Counter counter(String label) {
        Counter c = COUNTER_BY_LABEL.get(label);
        if (c != null) return c;
        if (counterCount == MAX_COUNTERS) return COUNTERS[MAX_COUNTERS - 1];
        c = new Counter(counterCount, label);
        COUNTERS[counterCount++] = c;
        COUNTER_BY_LABEL.put(label, c);
        return c;
    }

    public static void count(Counter c) {
        COUNTS.incrementAndGet(c.index);
    }

    public static long start() {
        return System.nanoTime();
    }

    public static void end(Key k, long startNanos) {
        record(k, System.nanoTime() - startNanos);
    }

    /** Adds one measured call of {@code nanos}. */
    public static void record(Key k, long nanos) {
        int i = k.index;
        TOTAL.addAndGet(i, nanos);
        CALLS.incrementAndGet(i);
        HIST.incrementAndGet(i * BUCKETS + bucket(nanos));
        long m;
        while (nanos > (m = MAX.get(i)) && !MAX.compareAndSet(i, m, nanos)) {
            /* retry */
        }
    }

    /** Opens the profiler zone of {@code k} and starts timing; pair with {@link #finish}. Main thread only. */
    public static long begin(Key k) {
        Zones z = zones;
        if (z != null) z.push(k.zone);
        return System.nanoTime();
    }

    /** Ends what {@link #begin} started: records the call and closes the zone. */
    public static void finish(Key k, long startNanos) {
        record(k, System.nanoTime() - startNanos);
        Zones z = zones;
        if (z != null) z.pop();
    }

    /** The profiler the zones go to (the host sets it once; null = none). */
    public static void zones(@Nullable Zones z) {
        zones = z;
    }

    private static int bucket(long nanos) {
        long micros = nanos >>> 10; // ~µs; bucket b holds [2^(b-1), 2^b)
        int b = 64 - Long.numberOfLeadingZeros(micros);
        return Math.min(b, BUCKETS - 1);
    }

    /** Takes the numbers since the last take (only keys that ran) and starts a new window. */
    public static Window take() {
        List<Row> rows = new ArrayList<>();
        int n;
        synchronized (Perf.class) {
            n = keyCount;
        }
        for (int i = 0; i < n; i++) {
            long calls = CALLS.getAndSet(i, 0);
            long total = TOTAL.getAndSet(i, 0);
            long max = MAX.getAndSet(i, 0);
            long[] h = new long[BUCKETS];
            long seen = 0;
            for (int b = 0; b < BUCKETS; b++) seen += h[b] = HIST.getAndSet(i * BUCKETS + b, 0);
            if (calls == 0) continue;
            long target = (long) Math.ceil(seen * 0.95), acc = 0;
            int pb = 0;
            for (; pb < BUCKETS; pb++) {
                acc += h[pb];
                if (acc >= target) break;
            }
            double edge = pb == 0 ? 0.001 : (double) (1L << pb) * 1024 / 1e6; // upper edge of the bucket, ms
            double maxMs = max / 1e6;
            rows.add(new Row(KEYS[i], calls, total / 1e6, maxMs, Math.min(edge, maxMs)));
        }
        List<CountRow> counts = new ArrayList<>();
        int cn;
        synchronized (Perf.class) {
            cn = counterCount;
        }
        for (int i = 0; i < cn; i++) counts.add(new CountRow(COUNTERS[i], COUNTS.getAndSet(i, 0)));
        return new Window(last.seq(), 0, rows, counts);
    }

    /**
     * The JSON object of a window for the {@code perf} debug row: {@code windowMs}, per key
     * {@code {calls, avgMs, maxMs, p95Ms, msPerSec}} (only keys that ran) and the counters and queue lengths given.
     */
    public static String report(Window w, long windowMs, @Nullable String queuesJson) {
        StringBuilder sb = new StringBuilder("{\"windowMs\":").append(windowMs);
        for (Row r : w.rows()) {
            sb.append(",\"")
                    .append(r.key().label())
                    .append("\":{\"calls\":")
                    .append(r.calls())
                    .append(",\"avgMs\":")
                    .append(round(r.avgMs()))
                    .append(",\"maxMs\":")
                    .append(round(r.maxMs()))
                    .append(",\"p95Ms\":")
                    .append(round(r.p95Ms()))
                    .append(",\"msPerSec\":")
                    .append(round(r.msPerSec(windowMs)))
                    .append('}');
        }
        for (CountRow c : w.counts())
            sb.append(",\"").append(c.counter().label()).append("\":").append(c.n());
        if (queuesJson != null && !queuesJson.isEmpty())
            sb.append(",\"queues\":").append(queuesJson);
        return sb.append('}').toString();
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** The F3-style line of the last window for the plain keys of {@code owner} ("" before the first window). */
    public static String line(String owner) {
        Window w = last;
        if (w.seq() == 0) return "";
        StringBuilder line = new StringBuilder(owner + " perf ms/s:");
        for (Row r : w.rows()) {
            if (r.key().contribution() || !r.key().owner().equals(owner)) continue;
            line.append(' ')
                    .append(r.key().label())
                    .append(' ')
                    .append(round(r.msPerSec(w.windowMs())))
                    .append("(max ")
                    .append(round(r.maxMs()))
                    .append(')');
        }
        for (CountRow c : w.counts())
            line.append(' ').append(c.counter().label()).append(' ').append(c.n());
        return line.toString();
    }

    /**
     * Whether a window is due at {@code nowMs}; true at most once per {@value #REPORT_MS} ms (the first call only
     * starts the window). Returns the window length in {@code windowOut[0]}.
     */
    public static boolean due(long nowMs, long[] windowOut) {
        long start = WINDOW_START.get();
        if (start == 0) {
            WINDOW_START.set(nowMs);
            return false;
        }
        if (nowMs - start < REPORT_MS) return false;
        windowOut[0] = nowMs - start;
        WINDOW_START.set(nowMs);
        return true;
    }

    /** Closes the window when it is due and keeps it as {@link #last}; true when it did. */
    public static boolean sample(long nowMs) {
        long[] w = new long[1];
        if (!due(nowMs, w)) return false;
        Window t = take();
        last = new Window(last.seq() + 1, w[0], t.rows(), t.counts());
        return true;
    }

    /** The last closed window (seq 0 before the first). */
    public static Window last() {
        return last;
    }

    /** Whether the Diagnostics "Measure performance" switch or a debug perf stream asks for windows. */
    public static boolean measuring() {
        return measuring;
    }

    public static void measuring(boolean on) {
        if (on && !measuring) WINDOW_START.set(0); // a fresh window
        measuring = on;
    }

    /** The contributions of the last window, slowest first by p95 ({@code byP95}) or by ms/s. */
    public static List<Row> top(int n, boolean byP95) {
        Window w = last;
        Comparator<Row> c = byP95
                ? Comparator.comparingDouble(Row::p95Ms)
                : Comparator.comparingDouble(r -> r.msPerSec(w.windowMs()));
        return w.rows().stream()
                .filter(r -> r.key().contribution())
                .sorted(c.reversed().thenComparing(r -> r.key().id()))
                .limit(n)
                .toList();
    }

    /**
     * The suggested budget of a contribution in ms (1 ms per tick contribution, 0.25 ms p95 per HUD element), or
     * 0 for kinds without one. Shown beside the numbers; nothing is enforced.
     */
    public static double suggestedBudgetMs(Key k) {
        String l = k.label();
        return l.startsWith("tick:") ? 1.0 : l.startsWith("hud:") ? 0.25 : 0;
    }

    /** The lines of the Performance section: the top {@code n} by p95 and by ms/s, with the suggested budgets. */
    public static List<String> topLines(int n) {
        Window w = last;
        List<String> out = new ArrayList<>();
        if (w.seq() == 0) return out;
        out.add("by p95 (ms):");
        for (Row r : top(n, true)) out.add("  " + line(r, w) + budget(r));
        out.add("by ms/s:");
        for (Row r : top(n, false)) out.add("  " + line(r, w) + budget(r));
        return out;
    }

    private static String line(Row r, Window w) {
        return r.key().label() + "  p95 " + round(r.p95Ms()) + "  " + round(r.msPerSec(w.windowMs())) + " ms/s  x"
                + r.calls();
    }

    private static String budget(Row r) {
        double b = suggestedBudgetMs(r.key());
        return b == 0 ? "" : "  (suggested " + b + ")";
    }

    /** Resets everything (tests). */
    public static void reset() {
        take();
        WINDOW_START.set(0);
        last = new Window(0, 0, List.of(), List.of());
        measuring = false;
    }
}
