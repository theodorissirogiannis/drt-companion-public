package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.id.Id;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One diagnostic event (version 1, an OpenTelemetry-style subset). It holds the raw message template and arguments; the
 * {@link Redactor} is applied when the line is written, so the rings keep what a bundle later scrubs.
 *
 * @param ts epoch milliseconds
 * @param sev the severity
 * @param mod the module that raised it ({@code drtcompanion:map})
 * @param kind tick, chat, hud, key, screen, hook, io, parser, init, lifecycle, perf or health
 * @param event the event name local to the module ({@code tile.save_failed})
 * @param msg the constant message template with {@code {}} placeholders
 * @param args the arguments, as text
 * @param exc the exception, or null
 * @param launch the launch id
 * @param session the session id, or null
 * @param run the run id, or null
 * @param op the op id, or null
 * @param thread the thread name
 */
public record DiagEvent(
        long ts,
        Severity sev,
        Id mod,
        String kind,
        String event,
        String msg,
        List<String> args,
        @Nullable Exc exc,
        String launch,
        @Nullable String session,
        @Nullable String run,
        @Nullable String op,
        String thread) {

    /** The event format version, the {@code v} of every line. */
    public static final int VERSION = 1;

    /** True for the events the file keeps: WARN and up, and the lifecycle kind at any level above DEBUG. */
    public boolean persisted() {
        return sev.atLeastWarn() || ("lifecycle".equals(kind) && sev != Severity.DEBUG) || "verbose".equals(kind);
    }

    /** The full event name: {@code <module id>/<event>}. */
    public String fullName() {
        return mod + "/" + event;
    }

    /** The message with its arguments filled in, scrubbed by {@code r}. */
    public String render(Redactor r) {
        StringBuilder sb = new StringBuilder();
        int at = 0;
        int arg = 0;
        while (true) {
            int i = msg.indexOf("{}", at);
            if (i < 0 || arg >= args.size()) break;
            sb.append(msg, at, i).append(args.get(arg++));
            at = i + 2;
        }
        sb.append(msg.substring(at));
        return r.scrub(sb.toString());
    }

    /** The JSON object of one line, names and paths scrubbed by {@code r}. */
    public JsonObject toJson(Redactor r) {
        JsonObject o = new JsonObject();
        o.addProperty("v", VERSION);
        o.addProperty("ts", ts);
        o.addProperty("sev", sev.name());
        o.addProperty("sevN", sev.number());
        o.addProperty("mod", mod.toString());
        o.addProperty("kind", kind);
        o.addProperty("event", fullName());
        o.addProperty("msg", r.scrub(msg));
        JsonArray a = new JsonArray();
        for (String s : args) a.add(r.scrub(s));
        o.add("args", a);
        if (exc != null) {
            JsonObject e = new JsonObject();
            e.addProperty("type", exc.type());
            e.addProperty("msg", r.scrub(exc.msg()));
            e.addProperty("fp", exc.fp());
            e.addProperty("stack", exc.stack());
            o.add("exc", e);
        }
        JsonObject ids = new JsonObject();
        ids.addProperty("launch", launch);
        if (session != null) ids.addProperty("session", session);
        if (run != null) ids.addProperty("run", run);
        if (op != null) ids.addProperty("op", op);
        o.add("ids", ids);
        o.addProperty("thread", thread);
        return o;
    }
}
