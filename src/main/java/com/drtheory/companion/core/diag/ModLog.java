package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.LogTag;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * A module's logger: the line in {@code latest.log} carries the {@code [DRT/<module>]} prefix, and the same call records a
 * {@link DiagEvent} in the rings and the launch file. The message is a constant template with {@code {}} placeholders; a
 * throwable as the last argument is the event's exception.
 */
public final class ModLog {

    private static final Logger LOG = ModInfo.LOGGER;

    private final Id module;
    private final String prefix;
    private final String kind;
    /** The module paths ({@code hud}, {@code hud/chat_feed}) whose DEBUG events are on; a path covers the ids under it. */
    private static final Set<String> VERBOSE = ConcurrentHashMap.newKeySet();

    private static volatile boolean anyVerbose;

    private ModLog(Id module, String kind) {
        this.module = module;
        this.prefix = LogTag.prefix(module.module());
        this.kind = kind;
    }

    /** The logger of {@code module} (an id such as {@code drtcompanion:map}); WARN and ERROR events are of kind {@code hook}. */
    public static ModLog of(Id module) {
        return new ModLog(module, "hook");
    }

    /** The same logger with {@code kind} (io, parser, init, ...) for its WARN and ERROR events. */
    public ModLog kind(String kind) {
        return new ModLog(module, kind);
    }

    /** Whether DEBUG events are built and recorded for this module (the switch of every logger of it, or of its parent module). */
    public boolean verbose() {
        if (!anyVerbose) return false;
        String path = module.path();
        for (String v : VERBOSE) if (path.equals(v) || path.startsWith(v + "/")) return true;
        return false;
    }

    /** Switches the DEBUG events of this logger's module on or off, for all of its loggers. */
    public void verbose(boolean on) {
        verbose(module, on);
    }

    /** Switches the DEBUG events of the module {@code id} on or off (Diagnostics, per-module verbose logging). */
    public static void verbose(Id id, boolean on) {
        if (on) VERBOSE.add(id.path());
        else VERBOSE.remove(id.path());
        anyVerbose = !VERBOSE.isEmpty();
    }

    /** Whether the module {@code id} has verbose logging on itself. */
    public static boolean verboseOn(Id id) {
        return VERBOSE.contains(id.path());
    }

    /** ERROR: logged and recorded; a trailing throwable is the exception. */
    public void error(String event, String template, Object... args) {
        LOG.error(prefix + template, args);
        emit(Severity.ERROR, kind, event, template, args);
    }

    /** WARN: logged and recorded. */
    public void warn(String event, String template, Object... args) {
        LOG.warn(prefix + template, args);
        emit(Severity.WARN, kind, event, template, args);
    }

    /** INFO: a lifecycle milestone, logged and recorded (and written to the launch file). */
    public void info(String event, String template, Object... args) {
        LOG.info(prefix + template, args);
        emit(Severity.INFO, "lifecycle", event, template, args);
    }

    /**
     * DEBUG: the message is built only when {@link #verbose()}. A verbose line is written at INFO level to {@code latest.log}
     * (marked {@code [verbose]}, so it shows at the default log level) and kept in the rings and the launch file as a DEBUG event.
     */
    public void debug(String event, Supplier<String> message) {
        if (!verbose()) return;
        String m = message.get();
        LOG.info(prefix + "[verbose] {}", m);
        emit(Severity.DEBUG, "verbose", event, "{}", new Object[] {m});
    }

    private void emit(Severity sev, String kind, String event, String template, Object[] args) {
        Throwable t = args.length > 0 && args[args.length - 1] instanceof Throwable x ? x : null;
        Object[] shown = t == null ? args : Arrays.copyOf(args, args.length - 1);
        Diag.emit(module, sev, kind, event, template, t, shown);
    }
}
