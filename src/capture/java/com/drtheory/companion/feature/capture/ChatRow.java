package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.session.Session;

/** One {@code chat_event} row of events.jsonl, written fluently: {@code ChatRow.of("zone").put(...).write()}. */
public final class ChatRow {
    /** The row layout version of {@code chat_event} rows (additive keys {@code v} and {@code src}, schema stays). */
    static final int VERSION = 1;

    /** The registry key of the chat rule being applied (set around {@link ChatEvents#apply}), or null. */
    private static String source;

    private final Json j;
    private final String src;

    private ChatRow(String kind) {
        j = Session.baseRow("chat_event").put("kind", kind);
        src = source;
        // Region / zone lines carry the player position: where (and at what Y) the server fires them.
        if (kind.equals("region") || kind.equals("zone")) Session.withPos(j);
    }

    /** Runs {@code body}; rows it writes name {@code ruleKey} (the registry key of the rule that read the line) as {@code src}. */
    public static void during(String ruleKey, Runnable body) {
        String previous = source;
        source = ruleKey;
        try {
            body.run();
        } finally {
            source = previous;
        }
    }

    public static ChatRow of(String kind) {
        return new ChatRow(kind);
    }

    public ChatRow put(String k, String v) {
        j.put(k, v);
        return this;
    }

    public ChatRow put(String k, long v) {
        j.put(k, v);
        return this;
    }

    public ChatRow put(String k, boolean v) {
        j.put(k, v);
        return this;
    }

    public ChatRow raw(String k, String v) {
        j.raw(k, v);
        return this;
    }

    public void write() {
        j.put("v", VERSION);
        if (src != null) j.put("src", src);
        Session.eventsWriter().write(j.toString());
    }
}
