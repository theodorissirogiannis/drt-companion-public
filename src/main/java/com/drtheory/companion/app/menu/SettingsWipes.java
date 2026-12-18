package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeJobs;
import com.drtheory.companion.core.wipe.WipeMove;
import com.drtheory.companion.core.wipe.Wipes;
import com.drtheory.companion.feature.run.RunStore;
import com.drtheory.companion.feature.shopping.ShopLog;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Wipes tab's state: the wipe list, the two-click archive and delete, and the moves, which run off the client thread
 * ({@link WipeJobs}) while the tab shows "Working…".
 */
final class SettingsWipes {

    private static final long ARM_MS = 4000L;

    private final Consumer<Runnable> client;
    private List<Wipe> wipes = new ArrayList<>();
    private volatile String status = "";
    private String armed;
    private long armedAt;

    /** @param client runs a task on the client thread */
    SettingsWipes(Consumer<Runnable> client) {
        this.client = client;
    }

    List<Wipe> wipes() {
        return wipes;
    }

    Wipe find(String id) {
        for (Wipe w : wipes) if (w.id().equals(id)) return w;
        return null;
    }

    /** Re-reads {@code wipes.json} (only while the Wipes tab shows it); true when it was read. */
    boolean reload(String tab) {
        if (!tab.equals("wipes") || Session.baseDir() == null) return false;
        wipes = Wipes.read(Session.baseDir());
        return true;
    }

    boolean busy() {
        return WipeJobs.busy();
    }

    String statusLine() {
        return busy() ? Lang.get("drtcompanion.menu.wipeWorking") : status;
    }

    /** Adds a wipe from the two fields. */
    void add(String date, String name) {
        if (Session.baseDir() == null) return;
        LocalDate d;
        try {
            d = LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            status = Lang.get("drtcompanion.menu.wipeBadDate");
            return;
        }
        Wipes.Added a = Wipes.add(Session.baseDir(), d, name, ZoneId.systemDefault());
        status = a.wipe().isPresent() ? "§aAdded " + a.wipe().get().name() : "§c" + a.error();
    }

    /** Whether {@code key} ({@code a:<id>} or {@code d:<id>}) was clicked once in the last 4 s. */
    boolean armed(String key, long now) {
        return key.equals(armed) && now - armedAt < ARM_MS;
    }

    private boolean confirm(String key, long now) {
        if (armed(key, now)) {
            armed = null;
            return true;
        }
        armed = key;
        armedAt = now;
        return false;
    }

    /** Archive (two clicks) or Restore (one) of the wipe; does nothing while a move runs. */
    void toggleArchive(String id, long now, Runnable reload) {
        Wipe w = find(id);
        File dir = Session.baseDir();
        if (w == null || dir == null || busy()) return;
        if (w.isArchived()) {
            run(() -> mover(dir).restore(id), reload);
        } else if (confirm("a:" + id, now)) {
            run(() -> mover(dir).archive(id, System.currentTimeMillis()), reload);
        }
    }

    /** Deletes an entry that holds no rows (two clicks). */
    void delete(String id, long now, Runnable reload) {
        Wipe w = find(id);
        if (w == null || Session.baseDir() == null || busy()) return;
        if (w.isArchived() && w.archived().total() > 0) {
            status = Lang.get("drtcompanion.menu.wipeRestoreFirst");
            return;
        }
        if (!confirm("d:" + id, now)) return;
        Wipes.remove(Session.baseDir(), id);
        status = "";
        reload.run();
    }

    private static WipeMove mover(File dir) {
        return new WipeMove(dir, ZoneId.systemDefault(), p -> {}, SettingsWipes::release);
    }

    /** A run folder is about to be renamed: a writer that still has a file open in it lets go. */
    private static void release(File folder) {
        for (var w : Session.routedWriters()) w.releaseIfIn(folder);
    }

    private void run(java.util.function.Supplier<WipeMove.Outcome> job, Runnable reload) {
        status = "";
        WipeJobs.run(
                job,
                out -> client.accept(() -> {
                    status = (out.ok() ? "§a" : "§c") + out.message();
                    RunStore.clearCache();
                    ShopLog.reload();
                    Session.chat(status);
                    reload.run();
                }));
    }

    /** The statistics switch (same one the lists show). */
    static String scopeLabel() {
        return StatsScope.label();
    }
}
