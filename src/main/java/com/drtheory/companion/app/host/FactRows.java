package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.fact.Fact;
import com.drtheory.companion.api.v0.fact.NamedFact;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.event.ListenerHandle;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.input.Inputs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The fact subscribers modules contribute ({@link ModuleContext.Facts}). A subscriber is recorded when its module
 * registers (the host starts before the dispatcher is built) and added by {@link #attach}; one registered later goes in
 * at once. Order per fact type: the host's table first, then the modules' in registration order.
 */
public final class FactRows {

    private static final ModLog LOG = ModLog.of(Id.of("event"));

    private record Row(Id owner, Class<Object> type, String id, Consumer<Object> subscriber) {}

    private final List<Row> rows = new ArrayList<>();
    private final List<ListenerHandle> handles = new ArrayList<>();
    private final List<Row> handleRows = new ArrayList<>();
    private volatile @Nullable Inputs target;

    /** The module-facing registrar of {@code owner}. */
    public ModuleContext.Facts forOwner(Id owner) {
        return new ModuleContext.Facts() {
            @Override
            @SuppressWarnings("unchecked")
            public <F> void subscribe(Class<F> type, String id, Consumer<F> subscriber) {
                add(new Row(owner, (Class<Object>) type, id, (Consumer<Object>) subscriber));
            }

            @Override
            @SuppressWarnings("unchecked")
            public void subscribe(Id factId, String id, Consumer<NamedFact> subscriber) {
                Consumer<NamedFact> byId = f -> {
                    if (f.id().equals(factId)) subscriber.accept(f);
                };
                add(new Row(
                        owner, (Class<Object>) (Class<?>) NamedFact.class, id, (Consumer<Object>) (Consumer<?>) byId));
            }

            @Override
            public <F extends Fact> void publish(F fact) {
                Inputs t = target;
                if (t == null) {
                    LOG.debug(
                            "fact-early",
                            () -> owner + " published " + fact.id() + " before the host was ready; dropped");
                    return;
                }
                t.publishFrom(owner, fact);
            }
        };
    }

    /** A subscriber of the same owner, type and id replaces the earlier one. */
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
        return a.owner().equals(b.owner()) && a.type() == b.type() && a.id().equals(b.id());
    }

    /** Adds every recorded subscriber to {@code inputs}, which later ones also go to (the composition root, once the table is built). */
    public synchronized void attach(Inputs inputs) {
        target = inputs;
        for (Row r : List.copyOf(rows)) attach(inputs, r);
    }

    private void attach(Inputs inputs, Row r) {
        handles.add(inputs.addFact(r.type(), r.owner(), r.id(), timed(r)));
        handleRows.add(r);
    }

    /** The subscriber, timed as {@code fact:<type>/<id>} with a profiler zone. */
    private static Consumer<Object> timed(Row r) {
        Perf.Key key = Perf.contribution("fact", r.owner().path(), r.type().getSimpleName() + "/" + r.id());
        Consumer<Object> s = r.subscriber();
        return f -> {
            long t = Perf.begin(key);
            try {
                s.accept(f);
            } finally {
                Perf.finish(key, t);
            }
        };
    }

    /** Drops what {@code owner} subscribed. */
    public synchronized void removeOwner(Id owner) {
        for (int i = handles.size() - 1; i >= 0; i--) {
            if (handleRows.get(i).owner().equals(owner)) {
                handles.get(i).remove();
                handles.remove(i);
                handleRows.remove(i);
            }
        }
        rows.removeIf(r -> r.owner().equals(owner));
    }

    /** The subscribers recorded so far as {@code owner type id}, for tests. */
    public synchronized List<String> describe() {
        return rows.stream()
                .map(r -> r.owner().path() + " " + r.type().getSimpleName() + " " + r.id())
                .toList();
    }
}
