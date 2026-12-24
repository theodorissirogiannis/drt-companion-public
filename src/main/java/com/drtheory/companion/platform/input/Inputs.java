package com.drtheory.companion.platform.input;

import com.drtheory.companion.core.event.Dispatcher;
import com.drtheory.companion.core.event.ListenerHandle;
import com.drtheory.companion.core.event.Phase;
import com.drtheory.companion.core.event.Topic;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Guard;
import com.drtheory.companion.core.io.Guard.FailMode;
import com.drtheory.companion.core.io.Guard.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The adapter between the game and {@link Dispatcher}: a mixin or a Fabric callback builds a record of this package and
 * calls {@link #dispatch}; the listeners registered for that record type run phase by phase (GUARD, MODIFY, DEFAULT,
 * MONITOR), in registration order within a phase, and the first one that returns true consumes it (a guard cancelling a
 * click, an action bar that DRT replaces). {@code app.InputTable} is the one place that lists them.
 */
public final class Inputs {

    /** The owner of listeners added without one (the order tests); the mod's own use {@link Builder#on(Class, Phase, Id, String, Handler)}. */
    private static final Id UNOWNED = Id.of("app");

    /** Record types dispatched on a network thread by design (the outgoing send, and the disconnect, which Fabric fires from whichever thread closes the connection). */
    private static final Set<String> ANY_THREAD = Set.of("SessionLeft", "Outbound");

    /** One consumer of a record type. */
    @FunctionalInterface
    public interface Handler<T> extends Dispatcher.Handler<T> {
        /** @return true when the input is consumed: later handlers do not see it, and a cancellable hook cancels */
        @Override
        boolean handle(T input);
    }

    private record Entry<T>(Class<T> type, Phase phase, Id owner, String id, Handler<T> handler) {}

    private record FactEntry<F>(Class<F> type, Id owner, String id, Consumer<F> subscriber) {}

    /** Collects the listeners; {@link #build} installs them into a new {@link Dispatcher}. */
    public static final class Builder {
        private final List<Entry<?>> entries = new ArrayList<>();
        private final List<FactEntry<?>> facts = new ArrayList<>();
        private Predicate<Id> runs = id -> true;

        /** Adds a listener of {@code phase} that may consume the input. */
        public <T> Builder on(Class<T> type, Phase phase, Id owner, String id, Handler<T> handler) {
            entries.add(new Entry<>(type, phase, owner, id, handler));
            return this;
        }

        /** Subscribes to a fact class (exact class); facts are delivered after the outermost dispatch ends. */
        public <F> Builder subscribe(Class<F> type, Id owner, String id, Consumer<F> subscriber) {
            facts.add(new FactEntry<>(type, owner, id, subscriber));
            return this;
        }

        /** Adds a listener of {@code phase} that only looks at the input. */
        public <T> Builder observe(Class<T> type, Phase phase, Id owner, String id, Consumer<T> observer) {
            return on(type, phase, owner, id, in -> {
                observer.accept(in);
                return false;
            });
        }

        /** As {@link #on}, wrapped by the guard: {@link FailMode#CANCEL} consumes on failure, never switches off. */
        public <T> Builder isolated(
                Class<T> type, Phase phase, Id owner, String id, String boundary, FailMode mode, Handler<T> handler) {
            return on(type, phase, owner, id, guarded(id, boundary, mode, handler));
        }

        /** A looking-only listener whose failure is logged at {@code boundary} and does not stop the later ones. */
        public <T> Builder observeIsolated(
                Class<T> type, Phase phase, Id owner, String id, String boundary, Consumer<T> observer) {
            return isolated(type, phase, owner, id, boundary, FailMode.PASS, in -> {
                observer.accept(in);
                return false;
            });
        }

        /** Adds a DEFAULT handler of no module that may consume the input (tests). */
        public <T> Builder on(Class<T> type, String id, Handler<T> handler) {
            return on(type, Phase.DEFAULT, UNOWNED, id, handler);
        }

        /** Adds a MONITOR handler of no module that only looks (tests). */
        public <T> Builder observe(Class<T> type, String id, Consumer<T> observer) {
            return observe(type, Phase.MONITOR, UNOWNED, id, observer);
        }

        /** Adds a DEFAULT handler of no module whose failure is logged at {@code boundary} (tests). */
        public <T> Builder isolated(Class<T> type, String id, String boundary, Handler<T> handler) {
            return isolated(type, Phase.DEFAULT, UNOWNED, id, boundary, FailMode.PASS, handler);
        }

        /** As above with a {@link FailMode} (tests). */
        public <T> Builder isolated(Class<T> type, String id, String boundary, FailMode mode, Handler<T> handler) {
            return isolated(type, Phase.DEFAULT, UNOWNED, id, boundary, mode, handler);
        }

        /** A MONITOR handler of no module whose failure is logged at {@code boundary} (tests). */
        public <T> Builder observeIsolated(Class<T> type, String id, String boundary, Consumer<T> observer) {
            return observeIsolated(type, Phase.MONITOR, UNOWNED, id, boundary, observer);
        }

        /** Who may run: a listener whose owner {@code runs} rejects is skipped (the module switches); default everyone. */
        public Builder ownersRun(Predicate<Id> runs) {
            this.runs = runs;
            return this;
        }

        public Inputs build() {
            return new Inputs(entries, facts, runs);
        }
    }

    /** {@code handler} under the shared failure guard (see {@link Builder#isolated}). */
    private static <T> Handler<T> guarded(String id, String boundary, FailMode mode, Handler<T> handler) {
        String guardId = "hook:" + id;
        return in -> Guard.shared()
                .call(guardId, boundary, Kind.INPUT, mode, () -> handler.handle(in), () -> mode == FailMode.CANCEL);
    }

    private static volatile Inputs active = new Inputs(List.of(), List.of(), id -> true);

    private final Dispatcher dispatcher = new Dispatcher();
    private final Map<Class<?>, Topic<?>> topics = new ConcurrentHashMap<>();

    private Inputs(List<Entry<?>> entries, List<FactEntry<?>> facts, Predicate<Id> runs) {
        dispatcher.runsOwners(runs);
        for (Entry<?> e : entries) register(e);
        for (FactEntry<?> f : facts) subscribe(f);
    }

    private <F> void subscribe(FactEntry<F> f) {
        dispatcher.subscribe(f.type(), f.owner(), f.id(), f.subscriber());
    }

    private <T> ListenerHandle register(Entry<T> e) {
        @SuppressWarnings("unchecked")
        Topic<T> topic = (Topic<T>) topics.computeIfAbsent(
                e.type(),
                t -> dispatcher.topic(
                        Id.of("input", t.getSimpleName().toLowerCase(java.util.Locale.ROOT)),
                        t,
                        ANY_THREAD.contains(t.getSimpleName())));
        return dispatcher.listen(topic, e.phase(), e.owner(), e.id(), e.handler());
    }

    /**
     * Adds a listener to this dispatcher after it was built (a module's row), wrapped by the guard like
     * {@link Builder#isolated}; it runs after the rows already in its phase. The handle removes it.
     */
    public <T> ListenerHandle add(
            Class<T> type, Phase phase, Id owner, String id, String boundary, FailMode mode, Handler<T> handler) {
        return register(new Entry<>(type, phase, owner, id, guarded(id, boundary, mode, handler)));
    }

    /** Subscribes to a fact type after this dispatcher was built (a module's subscriber); it runs after the ones already there. The handle removes it. */
    public <F> ListenerHandle addFact(Class<F> type, Id owner, String id, Consumer<F> subscriber) {
        return dispatcher.subscribe(type, owner, id, subscriber);
    }

    /** Publishes a fact a module owns: dropped while the owner does not run, checked against the owner's namespace (see {@link Dispatcher#publishFrom}). */
    public void publishFrom(Id owner, com.drtheory.companion.api.v0.fact.Fact fact) {
        dispatcher.publishFrom(owner, fact);
    }

    /** Whether a module's fact outside its own namespace throws or is dropped (tests; the dev client sets it from {@code -Ddrt.selftest}). */
    public void strictOwnership(boolean strict) {
        dispatcher.strictOwnership(strict);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Makes {@code inputs} the dispatcher every {@link #dispatch} call reaches (the composition root, once). */
    public static void install(Inputs inputs) {
        active = inputs;
    }

    /** The installed adapter's dispatcher: facts are published and drained here, and the main thread is bound. */
    public static Dispatcher dispatcher() {
        return active.dispatcher;
    }

    /** Once per client tick, on the main thread: binds the main thread on the first call, then delivers queued facts. */
    public static void tick() {
        Dispatcher d = active.dispatcher;
        if (!d.bound()) d.bindThread(Thread.currentThread());
        d.drain();
    }

    /** Hands {@code input} to the installed handlers of its type; true when one consumed it. */
    public static boolean dispatch(Object input) {
        return active.deliver(input);
    }

    /** Runs the handlers of {@code input}'s type in phase order, up to the first that consumes it. */
    @SuppressWarnings("unchecked")
    public boolean deliver(Object input) {
        Topic<Object> topic = (Topic<Object>) topics.get(input.getClass());
        return topic != null && dispatcher.dispatch(topic, input);
    }

    /** The handler ids of a record type, in the order they run (for the order test). */
    public List<String> ids(Class<?> type) {
        Topic<?> topic = topics.get(type);
        return topic == null ? List.of() : dispatcher.ids(topic);
    }

    /** Every record type that has handlers. */
    public Set<Class<?>> types() {
        return topics.keySet();
    }

    /** The listeners of a record type as {@code PHASE owner id}, in the order they run (for the phase test). */
    public List<String> describe(Class<?> type) {
        Topic<?> topic = topics.get(type);
        return topic == null ? List.of() : dispatcher.describe(topic);
    }
}
