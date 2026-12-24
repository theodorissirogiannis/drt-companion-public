package com.drtheory.companion.platform.debug;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.debug.DebugPrune;
import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;

/**
 * The disk side of the Debug settings: the sizes of {@code outside-runs/} and {@code debug/}, what the "older than N days"
 * button would delete, and that deletion, all off the client thread.
 */
public final class DebugDisk {

    /** How long the first click of a two-click button stays armed. */
    public static final long ARM_MS = 4000L;

    /** The one thread the folder walks and deletions run on. */
    private static final ExecutorService DISK =
            Workers.register("drt-settings-disk", "settings", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-settings-disk");
                t.setDaemon(true);
                return t;
            }));

    /** The sizes and what the button would delete (null until the first measure ends). */
    private static volatile DebugPrune.Measured measured;

    private static int measureGen;
    private static volatile int measuredDays = -1;
    private static volatile boolean pruning;
    private static long armedPruneAt;

    private DebugDisk() {}

    public static boolean pruning() {
        return pruning;
    }

    /** The first click arms the button, the second within 4 s confirms it (true). */
    public static boolean pruneClick(long now) {
        if (now - armedPruneAt >= ARM_MS) {
            armedPruneAt = now;
            return false;
        }
        armedPruneAt = 0;
        return true;
    }

    public static boolean pruneArmed(long now) {
        return now - armedPruneAt < ARM_MS;
    }

    private static List<File> open() {
        DebugSessions.Session cur = DebugStore.session();
        return cur == null ? List.of() : List.of(cur.dir());
    }

    /** Measures the folders on the disk thread; the newest answer is kept. */
    public static void measure() {
        if (Session.baseDir() == null) return;
        int days = Settings.DEBUG_KEEP_DAYS.get();
        int gen = ++measureGen;
        measuredDays = days;
        File dir = Session.baseDir();
        List<File> open = open();
        DISK.execute(() -> {
            DebugPrune.Measured m =
                    DebugPrune.measure(dir, System.currentTimeMillis(), days, open, ZoneId.systemDefault());
            if (gen == measureGen) measured = m;
        });
    }

    /** Deletes the sessions older than the age setting on the disk thread, then (on the client thread) says what went and measures again. */
    public static void pruneNow() {
        if (Session.baseDir() == null || pruning) return;
        int days = Settings.DEBUG_KEEP_DAYS.get();
        pruning = true;
        File dir = Session.baseDir();
        List<File> open = open();
        DISK.execute(() -> {
            DebugPrune.Pruned p = DebugPrune.prune(
                    dir, System.currentTimeMillis(), days, open, ZoneId.systemDefault(), Failures::info);
            Minecraft.getInstance().execute(() -> {
                pruning = false;
                Session.chat(Lang.get("drtcompanion.menu.debugPruned", p.folders(), days, DebugPrune.human(p.bytes())));
                measure();
            });
        });
    }

    public static String usageLine() {
        DebugPrune.Measured m = measured;
        return m == null
                ? Lang.get("drtcompanion.menu.diskMeasuring")
                : Lang.get(
                        "drtcompanion.menu.diskUse",
                        DebugPrune.human(m.usage().outsideRuns()),
                        DebugPrune.human(m.usage().debug()));
    }

    /** What the prune button would delete now ("3 folders, 12 MB"), empty until measured. */
    public static String pruneWhat() {
        if (measuredDays >= 0 && measuredDays != Settings.DEBUG_KEEP_DAYS.get()) measure();
        DebugPrune.Measured m = measured;
        return m == null
                ? ""
                : Lang.get("drtcompanion.menu.pruneCount", m.oldFolders(), DebugPrune.human(m.oldBytes()));
    }
}
