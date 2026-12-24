package com.drtheory.companion.app;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.diag.Perf;

/**
 * Closes the perf windows while someone measures: the Diagnostics "Measure performance" switch or the Debug perf
 * stream. With both off nothing is sampled, so the timers only add up in memory.
 */
final class PerfWindow {

    static void tick() {
        Perf.measuring(Settings.MEASURE_PERF.get() || Channels.PERF.on());
        if (Perf.measuring()) Perf.sample(System.currentTimeMillis());
    }

    private PerfWindow() {}
}
