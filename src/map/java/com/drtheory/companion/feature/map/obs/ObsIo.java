package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.MapSettings;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Where the observation files are written without holding up the game: JSON building and the file write run on background
 * threads ({@code map.scan.threads}, one thread when 1) from a copy taken on the main thread. A file always goes to the same
 * thread (by its path), so two saves of one file never run out of order; {@link #await} waits for one (exit, capture finish).
 */
public final class ObsIo {

    private static ExecutorService[] pool;

    private static synchronized ExecutorService forFile(File f) {
        if (pool == null) {
            pool = new ExecutorService[Math.max(1, Math.min(4, MapSettings.MAP_SCAN_THREADS.get()))];
            for (int i = 0; i < pool.length; i++) {
                final int n = i;
                pool[i] = Workers.register("drt-map-obs-io-" + n, "map", Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "drt-map-obs-io-" + n);
                    t.setDaemon(true);
                    return t;
                }));
            }
        }
        return pool[Math.floorMod(f.getPath().hashCode(), pool.length)];
    }

    /** Runs the task on the file's thread. */
    public static Future<?> submit(File file, Runnable task) {
        return forFile(file).submit(task);
    }

    /** Waits (up to 15 s) for a submitted task. */
    public static void await(Future<?> f) {
        JsonStore.await(f);
    }

    private ObsIo() {}
}
