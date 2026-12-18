package com.drtheory.companion.platform.input;

import com.drtheory.companion.core.io.Failures;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The one dispatcher for what the game hands the mod: a mixin or a Fabric callback builds a record of this package and
 * calls {@link #dispatch}; the handlers registered for that record type run in registration order, and the first one
 * that returns true consumes it (a guard cancelling a click, an action bar that DRT replaces). A plain ordered list per
 * type, no event bus: the order is the behaviour, and {@code app.InputTable} is the one place that lists it.
 */
public final class Inputs {

    /** One consumer of a record type. */
    @FunctionalInterface
    public interface Handler<T> {
        /** @return true when the input is consumed: later handlers do not see it, and a cancellable hook cancels */
        boolean handle(T input);
    }

    private record Entry<T>(String id, Handler<T> handler) {}

    /** Collects the handlers per record type, in the order they are added. */
    public static final class Builder {
        private final Map<Class<?>, List<Entry<?>>> lists = new HashMap<>();

        /** Adds a handler that may consume the input. */
        public <T> Builder on(Class<T> type, String id, Handler<T> handler) {
            lists.computeIfAbsent(type, k -> new ArrayList<>()).add(new Entry<>(id, handler));
            return this;
        }

        /** Adds a handler that only looks at the input. */
        public <T> Builder observe(Class<T> type, String id, Consumer<T> observer) {
            return on(type, id, in -> {
                observer.accept(in);
                return false;
            });
        }

        /** Adds a handler whose failure is logged at {@code boundary} and does not stop the later handlers. */
        public <T> Builder isolated(Class<T> type, String id, String boundary, Handler<T> handler) {
            return on(type, id, in -> {
                try {
                    return handler.handle(in);
                } catch (Throwable t) {
                    Failures.boundary(boundary, t);
                    return false;
                }
            });
        }

        /** Adds a looking-only handler whose failure is logged at {@code boundary} and does not stop the later ones. */
        public <T> Builder observeIsolated(Class<T> type, String id, String boundary, Consumer<T> observer) {
            return isolated(type, id, boundary, in -> {
                observer.accept(in);
                return false;
            });
        }

        public Inputs build() {
            Map<Class<?>, List<Entry<?>>> copy = new HashMap<>();
            lists.forEach((k, v) -> copy.put(k, List.copyOf(v)));
            return new Inputs(copy);
        }
    }

    private static volatile Inputs active = new Inputs(Map.of());

    private final Map<Class<?>, List<Entry<?>>> lists;

    private Inputs(Map<Class<?>, List<Entry<?>>> lists) {
        this.lists = lists;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Makes {@code inputs} the dispatcher every {@link #dispatch} call reaches (the composition root, once). */
    public static void install(Inputs inputs) {
        active = inputs;
    }

    /** Hands {@code input} to the installed handlers of its type; true when one consumed it. */
    public static boolean dispatch(Object input) {
        return active.deliver(input);
    }

    /** Runs the handlers of {@code input}'s type in order, up to the first that consumes it. */
    @SuppressWarnings("unchecked")
    public boolean deliver(Object input) {
        List<Entry<?>> list = lists.get(input.getClass());
        if (list == null) return false;
        for (Entry<?> e : list) if (((Handler<Object>) e.handler()).handle(input)) return true;
        return false;
    }

    /** The handler ids of a record type, in the order they run (for the order test). */
    public List<String> ids(Class<?> type) {
        return lists.getOrDefault(type, List.of()).stream().map(Entry::id).toList();
    }

    /** Every record type that has handlers. */
    public java.util.Set<Class<?>> types() {
        return lists.keySet();
    }
}
