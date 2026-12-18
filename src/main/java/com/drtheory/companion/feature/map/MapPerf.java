package com.drtheory.companion.feature.map;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * A lightweight profiler for the map's work: per subsystem the time spent (total, calls, longest single call) since the last
 * report. Wrap a piece of work with {@code long t = MapPerf.start(); ...; MapPerf.end(Sub.X, t);} (two {@code nanoTime} reads;
 * thread-safe, so the IO threads can report too). Every {@value #REPORT_MS} ms the debug logger writes a {@code perf} row
 * (see {@link #report}); the map screen shows {@link #line()} while debug logging is on. Pure (no Minecraft types).
 */
public final class MapPerf {

    /** The measured subsystems, in report order. */
    public enum Sub {
        SURFACE("surface"),
        CAVE_BAND("cave_band"),
        CAPTURE("capture"),
        ORE("ore"),
        CHESTS("chests"),
        PONDS("ponds"),
        WATER_FILL("water_fill"),
        SPAWNS("spawns"),
        LIVE_ENTITIES("live_entities"),
        REGION_LOG("region_log"),
        PNG_ENCODE("png_encode"),
        TEXTURE_UPLOAD("texture_upload"),
        OBS_SAVE("obs_save"),
        MINIMAP("minimap"),
        OVERLAYS("overlays"),
        TILES_DRAW("tiles_draw"),
        OV_CHESTS("ov_chests"),
        OV_ORES("ov_ores"),
        OV_SPAWNS("ov_spawns"),
        OV_PONDS("ov_ponds"),
        OV_MARKERS("ov_markers"),
        OV_REGIONS("ov_regions"),
        OV_ATLAS("ov_atlas"),
        OV_LIVE("ov_live"),
        PENDING("pending"),
        TOOLTIP("tooltip"),
        /** Rebuilding a spatial index after its set changed (VersionedIndex), building one grouping level (IconGroups) and the spawn join / merge of one sample. */
        INDEX_BUILD("index_build"),
        GROUP_BUILD("group_build"),
        SPAWN_MERGE("spawn_merge"),
        /** The region overlay's geometry build, which runs on a background thread. */
        REGION_BUILD("region_build");

        public final String id;

        Sub(String id) {
            this.id = id;
        }
    }

    public static final long REPORT_MS = 10_000L;

    /** Counters reported next to the timings: chunks scanned and chunks skipped because they were already done. */
    public enum Count {
        SCANNED("scanned"),
        SKIPPED_DONE("skipped_done"),
        CHEST_FOUND("chest_found"),
        CHEST_TYPED("chest_typed");
        public final String id;

        Count(String id) {
            this.id = id;
        }
    }

    private static final AtomicLongArray COUNTS = new AtomicLongArray(Count.values().length);

    public static void count(Count c) {
        COUNTS.incrementAndGet(c.ordinal());
    }

    private static final int N = Sub.values().length;
    private static final AtomicLongArray TOTAL = new AtomicLongArray(N),
            CALLS = new AtomicLongArray(N),
            MAX = new AtomicLongArray(N);
    private static final AtomicLong WINDOW_START = new AtomicLong();
    /** Last report's numbers per subsystem (ms per second of wall time), for {@link #line()}. */
    private static volatile String lastLine = "";

    public static long start() {
        return System.nanoTime();
    }

    public static void end(Sub s, long startNanos) {
        record(s, System.nanoTime() - startNanos);
    }

    /** Adds one measured call of {@code nanos}. */
    public static void record(Sub s, long nanos) {
        int i = s.ordinal();
        TOTAL.addAndGet(i, nanos);
        CALLS.incrementAndGet(i);
        long m;
        while (nanos > (m = MAX.get(i)) && !MAX.compareAndSet(i, m, nanos)) {
            /* retry */
        }
    }

    /** One subsystem's numbers of a window. */
    public record Row(Sub sub, long calls, double totalMs, double maxMs) {
        public double avgMs() {
            return calls == 0 ? 0 : totalMs / calls;
        }
    }

    /** Takes the numbers of the window since the last take and starts a new one. */
    public static Row[] take() {
        Row[] rows = new Row[N];
        for (int i = 0; i < N; i++) {
            rows[i] = new Row(
                    Sub.values()[i], CALLS.getAndSet(i, 0), TOTAL.getAndSet(i, 0) / 1e6, MAX.getAndSet(i, 0) / 1e6);
        }
        return rows;
    }

    /**
     * The JSON object of a window for the {@code perf} debug row: {@code windowMs}, per subsystem
     * {@code {calls, avgMs, maxMs, msPerSec}} (only subsystems that ran) and the queue lengths given.
     */
    public static String report(Row[] rows, long windowMs, String queuesJson) {
        StringBuilder sb = new StringBuilder("{\"windowMs\":").append(windowMs);
        double perSec = windowMs <= 0 ? 0 : 1000.0 / windowMs;
        StringBuilder line = new StringBuilder("map perf ms/s:");
        for (Row r : rows) {
            if (r.calls() == 0) continue;
            sb.append(",\"")
                    .append(r.sub().id)
                    .append("\":{\"calls\":")
                    .append(r.calls())
                    .append(",\"avgMs\":")
                    .append(round(r.avgMs()))
                    .append(",\"maxMs\":")
                    .append(round(r.maxMs()))
                    .append(",\"msPerSec\":")
                    .append(round(r.totalMs() * perSec))
                    .append('}');
            line.append(' ')
                    .append(r.sub().id)
                    .append(' ')
                    .append(round(r.totalMs() * perSec))
                    .append("(max ")
                    .append(round(r.maxMs()))
                    .append(')');
        }
        for (Count c : Count.values()) {
            long n = COUNTS.getAndSet(c.ordinal(), 0);
            sb.append(",\"").append(c.id).append("\":").append(n);
            line.append(' ').append(c.id).append(' ').append(n);
        }
        lastLine = line.toString();
        if (queuesJson != null && !queuesJson.isEmpty())
            sb.append(",\"queues\":").append(queuesJson);
        return sb.append('}').toString();
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** The F3-style line of the last window ("" before the first report). */
    public static String line() {
        return lastLine;
    }

    /**
     * Whether a report is due at {@code nowMs}; true at most once per {@value #REPORT_MS} ms (the first call only starts the window).
     * Returns the window length in {@code windowOut[0]}.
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

    /** Resets everything (tests). */
    public static void reset() {
        take();
        for (Count c : Count.values()) COUNTS.set(c.ordinal(), 0);
        WINDOW_START.set(0);
        lastLine = "";
    }

    private MapPerf() {}
}
