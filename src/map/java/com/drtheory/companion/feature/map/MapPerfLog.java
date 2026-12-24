package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.diag.Perf;

/**
 * Writes the {@code perf} debug rows, one per closed perf window ({@value Perf#REPORT_MS} ms, closed by the host while
 * debug logging is on), from the client tick.
 */
public final class MapPerfLog {

    private static long written;

    public static void tick() {
        if (!Channels.PERF.on()) return;
        Perf.Window w = Perf.last();
        if (w.seq() == written) return;
        written = w.seq();
        Channels.PERF.write(new ChannelRow.Perf(Perf.report(w, w.windowMs(), MapModule.perfQueues())));
    }

    private MapPerfLog() {}
}
