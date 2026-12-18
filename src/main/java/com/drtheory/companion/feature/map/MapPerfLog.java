package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;

/** Writes the {@code perf} debug rows: every {@value MapPerf#REPORT_MS} ms while debug logging is on, from the client tick. */
public final class MapPerfLog {

    private static final long[] WINDOW = new long[1];

    public static void tick() {
        if (!DebugStreams.on(Stream.PERF)) return;
        long now = System.currentTimeMillis();
        if (!MapPerf.due(now, WINDOW)) return;
        DebugLogger.perf(MapPerf.report(MapPerf.take(), WINDOW[0], MapModule.perfQueues()));
    }

    private MapPerfLog() {}
}
