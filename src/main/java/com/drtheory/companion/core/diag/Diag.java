package com.drtheory.companion.core.diag;

import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Workers;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The diagnostics of one launch: the ids, the two rings (all events 4,096, WARN and up 256), the fingerprint counts and the
 * launch's file. {@code app} creates one at start-up and {@link #install installs} it; the module loggers and {@code Failures}
 * reach it through {@link #emit}, which does nothing before that (or when an event cannot be built), so a failure report
 * can never fail.
 */
public final class Diag {

    /** Slots of the ring that keeps every event. */
    public static final int MAIN_SLOTS = 4096;

    /** Slots of the ring that keeps WARN and ERROR events. */
    public static final int ERROR_SLOTS = 256;

    private static volatile @Nullable Diag active;

    private final Ids ids;
    private final Ring<DiagEvent> main = new Ring<>(MAIN_SLOTS);
    private final Ring<DiagEvent> errors = new Ring<>(ERROR_SLOTS);
    private final Fingerprints fingerprints = new Fingerprints();
    private final Redactor redactor;
    private final DiagFile file;
    private final LongSupplier clock;
    private final Path dir;

    /**
     * @param dir the folder of the launch files ({@code drt-companion/core/diag})
     * @param io where the file is written: a background executor, never the game threads
     * @param clock epoch milliseconds
     * @param ids the launch's ids
     * @param redactor scrubs what is written
     * @param resource the fixed facts of the launch (mod, game, loader and Java versions, OS family), written once
     */
    public Diag(Path dir, Executor io, LongSupplier clock, Ids ids, Redactor redactor, Map<String, String> resource) {
        this.dir = dir;
        this.clock = clock;
        this.ids = ids;
        this.redactor = redactor;
        this.file = new DiagFile(dir, ids.launch(), io, redactor, resource);
    }

    /** Makes {@code d} the diagnostics that {@link #emit} reaches; {@code null} removes it. */
    public static void install(@Nullable Diag d) {
        active = d;
        Failures.sink(d == null ? null : Diag::fromFailures);
    }

    /** The installed diagnostics, or null when they are off this launch. */
    public static @Nullable Diag installed() {
        return active;
    }

    /** Prunes the old launch files (see {@link DiagRetention}). Run once at start-up, before the first event. */
    public int prune() {
        return DiagRetention.atStart(dir, clock.getAsLong());
    }

    /**
     * Records an event on the installed diagnostics, if any. {@code t} may be null; the arguments are kept as text. Never throws.
     */
    public static void emit(
            Id module, Severity sev, String kind, String event, String msg, @Nullable Throwable t, Object... args) {
        Diag d = active;
        if (d == null) return;
        try {
            d.record(module, sev, kind, event, msg, t, args);
        } catch (RuntimeException e) {
            // diagnostics must not become a second failure
        }
    }

    private static void fromFailures(
            Id module,
            Failures.Level level,
            String kind,
            String event,
            String msg,
            @Nullable Throwable t,
            Object... args) {
        emit(module, level == Failures.Level.INFO ? Severity.INFO : Severity.WARN, kind, event, msg, t, args);
    }

    /** Builds, rings and queues one event. */
    public DiagEvent record(
            Id module, Severity sev, String kind, String event, String msg, @Nullable Throwable t, Object... args) {
        List<String> text = new ArrayList<>(args.length);
        for (Object a : args) text.add(String.valueOf(a));
        Exc exc = t == null ? null : fingerprints.describe(t);
        DiagEvent e = new DiagEvent(
                clock.getAsLong(),
                sev,
                module,
                kind,
                event,
                msg,
                List.copyOf(text),
                exc,
                ids.launch(),
                ids.session(),
                ids.run(),
                null,
                Thread.currentThread().getName());
        main.add(e);
        if (sev.atLeastWarn()) errors.add(e);
        if (e.persisted()) file.write(e);
        return e;
    }

    /** The launch, session and run ids. */
    public Ids ids() {
        return ids;
    }

    /** Every recent event, oldest first (up to 4,096). */
    public List<DiagEvent> recent() {
        return main.snapshot();
    }

    /** The recent WARN and ERROR events, oldest first (up to 256). */
    public List<DiagEvent> recentErrors() {
        return errors.snapshot();
    }

    /** How often each exception group was seen this launch. */
    public Map<String, Integer> fingerprintCounts() {
        return fingerprints.counts();
    }

    /** The mod's registered background executors. */
    public List<Workers.Info> workers() {
        return Workers.list();
    }

    /** The scrubber of this launch's file. */
    public Redactor redactor() {
        return redactor;
    }

    /** The path of this launch's file (it exists once the first event is written). */
    public Path file() {
        return file.file();
    }

    /** Queues the closing of the file after the pending lines. */
    public void close() {
        file.close();
    }
}
