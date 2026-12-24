package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.platform.debug.DebugDisk;
import com.drtheory.companion.platform.debug.DebugStore;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.List;

/**
 * The Debug tab's session list: the session folders and their two-click deletes. The disk measures and the "older than N
 * days" button are {@link DebugDisk}'s, shown by the debug module's page.
 */
final class SettingsDebug {

    /** How long the first click of a two-click delete stays armed. */
    static final long ARM_MS = DebugDisk.ARM_MS;

    /** Debug session folders (newest first), reloaded when the tab opens, on a delete and every second. */
    private List<DebugSessions.Info> sessions = new ArrayList<>();
    /** Two-click delete: the folder armed by the first click and when (expires after 4 s), like Run history. */
    private String armedSession;

    private long armedAt;

    List<DebugSessions.Info> sessions() {
        return sessions;
    }

    /** Re-read the session folders (only while the Debug tab shows them); true when they were read. */
    boolean reload(String tab) {
        if (!tab.equals("debug") || Session.baseDir() == null) return false;
        sessions = DebugStore.sessions().list();
        return true;
    }

    DebugSessions.Info sessionInfo(String name) {
        for (DebugSessions.Info i : sessions) if (i.name().equals(name)) return i;
        return null;
    }

    static boolean active(String folder) {
        DebugSessions.Session cur = DebugStore.session();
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
        DebugStore.sessions().delete(name);
        return true;
    }

    boolean sessionArmed(String name, long now) {
        return name.equals(armedSession) && now - armedAt < ARM_MS;
    }

    String usageLine() {
        return DebugDisk.usageLine();
    }
}
