package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.Workers;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Where archive and restore run: one background thread, never the render thread. The lists ask {@link #busy} to show their busy
 * state and {@link #generation} to notice that the files changed under them and load again.
 */
public final class WipeJobs {

    private static final ExecutorService POOL =
            Workers.register("drt-wipe-move", "wipe", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-wipe-move");
                t.setDaemon(true);
                return t;
            }));
    private static final AtomicInteger RUNNING = new AtomicInteger();
    private static final AtomicInteger FINISHED = new AtomicInteger();

    private WipeJobs() {}

    /** Whether a move is running or queued. */
    public static boolean busy() {
        return RUNNING.get() > 0;
    }

    /** Counts up each time a move ends, so a screen that loaded earlier knows its rows are stale. */
    public static int generation() {
        return FINISHED.get();
    }

    /**
     * Runs {@code job} on the move thread; {@code then} gets its outcome on that thread (a screen hops to the client thread). A job
     * that throws counts as a failure.
     */
    public static void run(Supplier<WipeMove.Outcome> job, Consumer<WipeMove.Outcome> then) {
        RUNNING.incrementAndGet();
        POOL.execute(() -> {
            WipeMove.Outcome out;
            try {
                out = job.get();
            } catch (RuntimeException e) {
                out = new WipeMove.Outcome(false, "Failed: " + e.getMessage());
            } finally {
                RUNNING.decrementAndGet();
                FINISHED.incrementAndGet();
            }
            then.accept(out);
        });
    }
}
