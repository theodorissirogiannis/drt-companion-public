package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugPrune;
import com.drtheory.companion.feature.debug.DebugSessions;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * The Debug tab's session state: the session folders, the two-click deletes and the disk measures and deletions
 * that run off the client thread.
 */
final class SettingsDebug {

    /** How long the first click of a two-click delete stays armed. */
    static final long ARM_MS = 4000L;

    /** The one thread the folder walks and deletions of this page run on. */
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "drt-settings-disk");
        t.setDaemon(true);
        return t;
    });

    private final Consumer<Runnable> client;
    private final IntSupplier keepDays;

    /** Debug session folders (newest first), reloaded when the tab opens, on a delete and every second. */
    private List<DebugSessions.Info> sessions = new ArrayList<>();
    /** Two-click delete: the folder armed by the first click and when (expires after 4 s), like Run history. */
    private String armedSession;

    private long armedAt;
    /** The same for the "older than N days" button. */
    private long armedPruneAt;
    /** Sizes of outside-runs/ and debug/ and what the button would delete, measured off the client thread (null until the first measure ends). */
    private volatile DebugPrune.Measured measured;

    private int measureGen;
    private volatile boolean pruning;

    /**
     * @param client runs a task on the client thread
     * @param keepDays the age in days after which a debug session counts as old
     */
    SettingsDebug(Consumer<Runnable> client, IntSupplier keepDays) {
        this.client = client;
        this.keepDays = keepDays;
    }

    List<DebugSessions.Info> sessions() {
        return sessions;
    }

    boolean pruning() {
        return pruning;
    }

    /** Re-read the session folders (only while the Debug tab shows them); true when they were read. */
    boolean reload(String tab) {
        if (!tab.equals("debug") || Session.baseDir() == null) return false;
        sessions = DebugLogger.sessions().list();
        return true;
    }

    DebugSessions.Info sessionInfo(String name) {
        for (DebugSessions.Info i : sessions) if (i.name().equals(name)) return i;
        return null;
    }

    static boolean active(String folder) {
        DebugSessions.Session cur = DebugLogger.session();
        return cur != null && cur.name().equals(folder);
    }

    /** The first click arms a session's delete, the second within 4 s deletes it (true). */
    boolean deleteSession(String name, long now) {
        if (!name.equals(armedSession) || now - armedAt >= ARM_MS) {
            armedSession = name;
            armedAt = now;
            return false;
        }
        armedSession = null;
        DebugLogger.sessions().delete(name);
        return true;
    }

    boolean sessionArmed(String name, long now) {
        return name.equals(armedSession) && now - armedAt < ARM_MS;
    }

    /** The first click arms the "older than N days" button, the second within 4 s confirms it (true). */
    boolean pruneClick(long now) {
        if (now - armedPruneAt >= ARM_MS) {
            armedPruneAt = now;
            return false;
        }
        armedPruneAt = 0;
        return true;
    }

    boolean pruneArmed(long now) {
        return now - armedPruneAt < ARM_MS;
    }

    /** Measures the folders on the disk thread; the newest answer is kept. */
    void measure() {
        if (Session.baseDir() == null) return;
        int days = keepDays.getAsInt();
        int gen = ++measureGen;
        File dir = Session.baseDir();
        DebugSessions.Session cur = DebugLogger.session();
        List<File> open = cur == null ? List.of() : List.of(cur.dir());
        DISK.execute(() -> {
            DebugPrune.Measured m =
                    DebugPrune.measure(dir, System.currentTimeMillis(), days, open, ZoneId.systemDefault());
            if (gen == measureGen) measured = m;
        });
    }

    /**
     * Deletes the sessions older than the age setting on the disk thread, then (on the client thread) says what went, runs
     * {@code reload} and measures again.
     */
    void pruneNow(Runnable reload) {
        if (Session.baseDir() == null || pruning) return;
        int days = keepDays.getAsInt();
        pruning = true;
        File dir = Session.baseDir();
        DebugSessions.Session cur = DebugLogger.session();
        List<File> open = cur == null ? List.of() : List.of(cur.dir());
        DISK.execute(() -> {
            DebugPrune.Pruned p = DebugPrune.prune(
                    dir, System.currentTimeMillis(), days, open, ZoneId.systemDefault(), Failures::info);
            client.accept(() -> {
                pruning = false;
                Session.chat(Lang.get("drtcompanion.menu.debugPruned", p.folders(), days, DebugPrune.human(p.bytes())));
                reload.run();
                measure();
            });
        });
    }

    String usageLine() {
        DebugPrune.Measured m = measured;
        return m == null
                ? Lang.get("drtcompanion.menu.diskMeasuring")
                : Lang.get(
                        "drtcompanion.menu.diskUse",
                        DebugPrune.human(m.usage().outsideRuns()),
                        DebugPrune.human(m.usage().debug()));
    }

    String pruneLabel() {
        int days = keepDays.getAsInt();
        DebugPrune.Measured m = measured;
        String what = m == null
                ? ""
                : Lang.get("drtcompanion.menu.pruneCount", m.oldFolders(), DebugPrune.human(m.oldBytes()));
        return Lang.get("drtcompanion.menu.pruneLabel", days) + what;
    }
}
