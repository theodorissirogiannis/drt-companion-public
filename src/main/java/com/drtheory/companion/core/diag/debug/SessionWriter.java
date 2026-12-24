package com.drtheory.companion.core.diag.debug;

import com.drtheory.companion.core.io.RoutedWriter;

/**
 * One debug file ({@code entities.jsonl} ...) of whichever debug session is running. Unlike {@link RoutedWriter} the
 * target never depends on the farming run: a run starting or ending doesn't move or split the file. Rows written while
 * no session runs are dropped (debug capture is off).
 */
public final class SessionWriter {

    private final DebugSessions sessions;
    private final String file;

    public SessionWriter(DebugSessions sessions, String file) {
        this.sessions = sessions;
        this.file = file;
    }

    public void write(String json) {
        DebugSessions.Session s = sessions.current();
        if (s != null) s.write(file, json);
    }
}
