package com.drtheory.companion.feature.run;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.session.Session;

/** One {@code chat_event} row of events.jsonl, written fluently: {@code ChatRow.of("zone").put(...).write()}. */
final class ChatRow {
    private final Json j;

    private ChatRow(String kind) {
        j = Session.baseRow("chat_event").put("kind", kind);
        // Region / zone lines carry the player position: where (and at what Y) the server fires them.
        if (kind.equals("region") || kind.equals("zone")) Session.withPos(j);
    }

    static ChatRow of(String kind) {
        return new ChatRow(kind);
    }

    ChatRow put(String k, String v) {
        j.put(k, v);
        return this;
    }

    ChatRow put(String k, long v) {
        j.put(k, v);
        return this;
    }

    ChatRow put(String k, boolean v) {
        j.put(k, v);
        return this;
    }

    ChatRow raw(String k, String v) {
        j.raw(k, v);
        return this;
    }

    void write() {
        Session.eventsWriter().write(j.toString());
    }
}
