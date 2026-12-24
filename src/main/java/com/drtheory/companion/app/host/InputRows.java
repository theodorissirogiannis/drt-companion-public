package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.event.ListenerHandle;
import com.drtheory.companion.core.event.Phase;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard.FailMode;
import com.drtheory.companion.platform.input.Inputs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The input rows modules contribute ({@link ModuleContext.Inputs}). A row is recorded when its module registers (the
 * host starts before the dispatcher is built) and added to the dispatcher by {@link #attach}; one registered later (a
 * module switched on after launch) goes in at once. Order: the dispatcher runs the phases in order and, inside a phase,
 * the rows in the order they were added, so a module's row always comes after the host's own rows of its phase and
 * its {@link Phase#GUARD} rows before everything else.
 *
 * <p>A {@link InputFailure#CANCEL} row is a fail-closed guard: {@link #removeOwner} (a module that crashed or was left
 * unsatisfied) keeps it, so it keeps refusing; only the module's switch ({@code ModuleStates.runs}) stops it.
 */
public final class InputRows {

    private record Row(
            Id owner,
            Class<Object> type,
            Phase phase,
            String id,
            String boundary,
            FailMode mode,
            Predicate<Object> handler) {}

    private final List<Row> rows = new ArrayList<>();
    private final List<ListenerHandle> handles = new ArrayList<>();
    private final List<Row> handleRows = new ArrayList<>();
    private @Nullable Inputs target;

    /** The module-facing registrar of {@code owner}. */
    public ModuleContext.Inputs forOwner(Id owner) {
        return new ModuleContext.Inputs() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> void row(
                    Class<T> type,
                    InputPhase phase,
                    String id,
                    String boundary,
                    InputFailure onFailure,
                    Predicate<T> handler) {
                add(new Row(
                        owner,
                        (Class<Object>) type,
                        Phase.valueOf(phase.name()),
                        id,
                        boundary,
                        onFailure == InputFailure.CANCEL ? FailMode.CANCEL : FailMode.PASS,
                        (Predicate<Object>) handler));
            }
        };
    }

    /** A row of the same owner, type, phase and id replaces the earlier one (a crashed module registering again keeps one guard). */
    private synchronized void add(Row row) {
        for (int i = handleRows.size() - 1; i >= 0; i--) {
            if (same(handleRows.get(i), row)) {
                handles.get(i).remove();
                handles.remove(i);
                handleRows.remove(i);
            }
        }
        rows.removeIf(r -> same(r, row));
        rows.add(row);
        if (target != null) attach(target, row);
    }

    private static boolean same(Row a, Row b) {
        return a.owner().equals(b.owner()) && a.type() == b.type() && a.phase() == b.phase() && a.id().equals(b.id());
    }

    /** Adds every recorded row to {@code inputs}, which later rows also go to (the composition root, once the table is built). */
    public synchronized void attach(Inputs inputs) {
        target = inputs;
        for (Row r : List.copyOf(rows)) attach(inputs, r);
    }

    private void attach(Inputs inputs, Row r) {
        ListenerHandle h = inputs.add(r.type(), r.phase(), r.owner(), r.id(), r.boundary(), r.mode(), timed(r)::test);
        handles.add(h);
        handleRows.add(r);
    }

    /** The row's handler, timed as {@code input:<type>/<id>} with a profiler zone. */
    private static Predicate<Object> timed(Row r) {
        Perf.Key key = Perf.contribution("input", r.owner().path(), r.type().getSimpleName() + "/" + r.id());
        Predicate<Object> h = r.handler();
        return in -> {
            long t = Perf.begin(key);
            try {
                return h.test(in);
            } finally {
                Perf.finish(key, t);
            }
        };
    }

    /** Drops what {@code owner} registered except its fail-closed ({@link FailMode#CANCEL}) rows. */
    public synchronized void removeOwner(Id owner) {
        for (int i = handles.size() - 1; i >= 0; i--) {
            Row r = handleRows.get(i);
            if (r.owner().equals(owner) && r.mode() != FailMode.CANCEL) {
                handles.get(i).remove();
                handles.remove(i);
                handleRows.remove(i);
            }
        }
        rows.removeIf(r -> r.owner().equals(owner) && r.mode() != FailMode.CANCEL);
    }

    /** The module that registered the row {@code rowId} (the id the module gave it), or null when no module did. */
    public synchronized @Nullable Id ownerOf(String rowId) {
        for (Row r : rows) if (r.id().equals(rowId)) return r.owner();
        return null;
    }

    /** The rows recorded so far as {@code PHASE owner id}, for tests. */
    public synchronized List<String> describe() {
        return rows.stream()
                .map(r -> r.phase() + " " + r.owner().path() + " " + r.id() + " " + r.mode())
                .toList();
    }
}
