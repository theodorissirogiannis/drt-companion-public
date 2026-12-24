package com.drtheory.companion.platform.debug;

import com.drtheory.companion.core.diag.debug.DebugPrune;
import com.drtheory.companion.core.diag.debug.DebugSessions;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.time.ZoneId;
import net.minecraft.client.Minecraft;

/**
 * The debug session folders ({@code drt-companion/debug/}) of this game run: the session manager the Settings Debug tab
 * lists and prunes and the capture module writes to, and the one place a session is closed (the module's tick, the
 * game's stop hook). It lives in the core so a session always closes, and the tab lists old sessions, with the capture
 * module off or absent.
 */
public final class DebugStore {

    private static DebugSessions sessions;

    static {
        DebugPrune.currentSession(DebugStore::session);
    }

    /** The session manager (folders under drt-companion/debug/). */
    public static synchronized DebugSessions sessions() {
        if (sessions == null) {
            sessions = new DebugSessions(
                    new File(Session.baseDir(), "debug"),
                    System::currentTimeMillis,
                    new DebugSessions.Meta() {
                        @Override
                        public String server() {
                            return Session.server();
                        }

                        @Override
                        public String player() {
                            Minecraft mc = Minecraft.getInstance();
                            return mc != null && mc.player != null
                                    ? mc.player.getName().getString()
                                    : null;
                        }

                        @Override
                        public String modVersion() {
                            return ModVersion.VERSION;
                        }
                    },
                    ZoneId.systemDefault());
        }
        return sessions;
    }

    /** The running debug session, or null. */
    public static DebugSessions.Session session() {
        return sessions == null ? null : sessions.current();
    }

    /**
     * Flushes the running session's files (the session's periodic flush). A session whose streams no longer write (the
     * Debug module switched off, or the world left) is ended instead: the module's own tick does not run while the
     * module is off, so the core's autosave closes it.
     */
    public static void flush() {
        DebugSessions.Session s = session();
        if (s == null) return;
        if (!DebugStreams.any()) end();
        else s.flush();
    }

    /**
     * Ends the running session, if any: end time into session.json, then the size cap.
     *
     * @return whether a session was open
     */
    public static boolean end() {
        if (sessions == null || sessions.current() == null) return false;
        sessions.end();
        DebugPrune.capAsync(Session.baseDir());
        return true;
    }

    private DebugStore() {}
}
