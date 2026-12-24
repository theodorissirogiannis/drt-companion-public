package com.drtheory.companion.core.event;

import com.drtheory.companion.api.v0.fact.Fact;
import com.drtheory.companion.core.diag.ModLog;
import com.drtheory.companion.core.id.Id;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The one typed dispatcher. Explicit registration, named {@link Phase}s, owner-attributed removable listeners, main
 * thread only; no reflection or annotation subscription.
 *
 * <p><b>Inputs</b> are what the game hands the mod. {@link #dispatch} runs the listeners of the input's {@link Topic}
 * synchronously: phases in order, registration order within a phase, up to the first that consumes the input.
 * <b>Facts</b> are what the mod concludes. {@link #publish} queues the fact; it is delivered to the subscribers of its
 * class breadth-first (a fact published while delivering goes to the end of the queue) when the outermost dispatch
 * ends or on {@link #drain} (once per tick).
 *
 * <p>Listener lists are copy-on-write arrays rebuilt on register and remove, never on dispatch, so a steady-state
 * dispatch allocates nothing; a listener removed during a dispatch is skipped from then on without disturbing the
 * others.
 */
public final class Dispatcher {

    /** One consumer of an input. */
    @FunctionalInterface
    public interface Handler<T> {
        /** @return true when the input is consumed: later listeners do not see it */
        boolean handle(T input);
    }

    private static final ModLog LOG = ModLog.of(Id.of("event"));
    private static final Phase[] PHASES = Phase.values();
    private static final Entry<?>[] NONE = new Entry<?>[0];

    private static final class Entry<T> implements ListenerHandle {
        final Dispatcher owner;
        final Object key;
        final Phase phase;
        final Id module;
        final String id;
        final Handler<T> handler;
        volatile boolean removed;

        Entry(Dispatcher dispatcher, Object key, Phase phase, Id module, String id, Handler<T> handler) {
            this.owner = dispatcher;
            this.key = key;
            this.phase = phase;
            this.module = module;
            this.id = id;
            this.handler = handler;
        }

        @Override
        public Id owner() {
            return module;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public void remove() {
            if (removed) return;
            removed = true;
            owner.unregister(this);
        }
    }

    /** Per topic: one copy-on-write array per phase. */
    private static final class Slot {
        final Entry<?>[][] phases = new Entry<?>[PHASES.length][];

        Slot() {
            Arrays.fill(phases, NONE);
        }
    }

    private final Map<Id, Topic<?>> topics = new HashMap<>();
    private final Map<Topic<?>, Slot> slots = new IdentityHashMap<>();
    private final Map<Class<?>, Entry<?>[]> subscribers = new HashMap<>();
    private final ArrayDeque<Object> queue = new ArrayDeque<>();
    private int depth;
    private boolean draining;
    private volatile @Nullable Thread main;
    private volatile boolean strictThread = Boolean.getBoolean("drt.selftest");
    private boolean offThreadLogged;
    private volatile boolean strictOwnership = Boolean.getBoolean("drt.selftest");
    private final Set<String> droppedLogged = new HashSet<>();
    private volatile Predicate<Id> runs = id -> true;

    /**
     * Sets who may run: a listener (or fact subscriber) whose owner {@code runs} answers false for is skipped, and runs
     * again when it answers true (the module host's switch and state). The default lets every owner run.
     */
    public void runsOwners(Predicate<Id> runs) {
        this.runs = runs;
    }

    /** The topic {@code id} carrying {@code type}; the same instance on every call. */
    public <T> Topic<T> topic(Id id, Class<T> type) {
        return topic(id, type, false);
    }

    /**
     * As {@link #topic(Id, Class)}; {@code anyThread} marks an input dispatched on a network thread by design (its
     * listeners must be thread-safe, and facts are not drained there).
     */
    @SuppressWarnings("unchecked")
    public <T> Topic<T> topic(Id id, Class<T> type, boolean anyThread) {
        Topic<?> existing = topics.get(id);
        if (existing != null) {
            if (existing.type() != type || existing.anyThread() != anyThread) {
                throw new IllegalStateException("topic " + id + " exists with another type");
            }
            return (Topic<T>) existing;
        }
        Topic<T> t = new Topic<>(id, type, anyThread);
        topics.put(id, t);
        slots.put(t, new Slot());
        return t;
    }

    /** Sets the main thread: {@link #dispatch} and {@link #publish} from another thread are then refused. */
    public void bindThread(Thread thread) {
        this.main = thread;
    }

    /** True once {@link #bindThread} was called. */
    public boolean bound() {
        return main != null;
    }

    /** True: an off-thread call throws (tests, dev); false: it logs once and is dropped (production). */
    public void strictThread(boolean strict) {
        this.strictThread = strict;
    }

    /** Registers an input listener. */
    public <T> ListenerHandle listen(Topic<T> topic, Phase phase, Id owner, String id, Handler<T> handler) {
        Entry<T> e = new Entry<>(this, topic, phase, owner, id, handler);
        Slot slot = slots.get(topic);
        if (slot == null) throw new IllegalArgumentException("topic of another dispatcher: " + topic);
        synchronized (this) {
            slot.phases[phase.ordinal()] = append(slot.phases[phase.ordinal()], e);
        }
        return e;
    }

    /** Subscribes to a fact class (exact class); facts are observed, never consumed. */
    public <F> ListenerHandle subscribe(Class<F> type, Id owner, String id, Consumer<F> subscriber) {
        Entry<F> e = new Entry<>(this, type, Phase.MONITOR, owner, id, f -> {
            subscriber.accept(f);
            return false;
        });
        synchronized (this) {
            subscribers.merge(type, new Entry<?>[] {e}, (old, one) -> append(old, e));
        }
        return e;
    }

    private static Entry<?>[] append(Entry<?>[] old, Entry<?> e) {
        Entry<?>[] next = Arrays.copyOf(old, old.length + 1);
        next[old.length] = e;
        return next;
    }

    private synchronized void unregister(Entry<?> e) {
        if (e.key instanceof Class<?> c) {
            subscribers.computeIfPresent(c, (k, arr) -> without(arr, e));
        } else {
            Slot slot = slots.get((Topic<?>) e.key);
            if (slot == null) return;
            slot.phases[e.phase.ordinal()] = without(slot.phases[e.phase.ordinal()], e);
        }
    }

    private static Entry<?>[] without(Entry<?>[] arr, Entry<?> e) {
        int at = -1;
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == e) at = i;
        }
        if (at < 0) return arr;
        if (arr.length == 1) return NONE;
        Entry<?>[] next = new Entry<?>[arr.length - 1];
        System.arraycopy(arr, 0, next, 0, at);
        System.arraycopy(arr, at + 1, next, at, arr.length - at - 1);
        return next;
    }

    private boolean onMain() {
        Thread m = main;
        return m == null || m == Thread.currentThread();
    }

    private void refuse(String what) {
        if (strictThread) throw new IllegalStateException(what + " off the main thread: " + Thread.currentThread());
        if (!offThreadLogged) {
            offThreadLogged = true;
            LOG.warn("off-thread", "{} off the main thread ({}); dropped (logged once)", what, Thread.currentThread());
        }
    }

    /** Runs the listeners of {@code topic} on {@code input}; true when one consumed it. */
    public <T> boolean dispatch(Topic<T> topic, T input) {
        Slot slot = slots.get(topic);
        if (slot == null) return false;
        if (!onMain()) {
            if (!topic.anyThread()) {
                refuse("dispatch " + topic.id());
                return false;
            }
            return run(slot, input);
        }
        depth++;
        try {
            return run(slot, input);
        } finally {
            if (--depth == 0) drain();
        }
    }

    @SuppressWarnings("unchecked")
    private boolean run(Slot slot, Object input) {
        Predicate<Id> may = runs;
        for (Entry<?>[] arr : slot.phases) {
            for (Entry<?> e : arr) {
                if (!e.removed && may.test(e.module) && ((Handler<Object>) e.handler).handle(input)) return true;
            }
        }
        return false;
    }

    /** Queues a fact for its subscribers; delivered at once when no dispatch or drain is in progress, else when the outermost dispatch ends or on {@link #drain}. */
    public void publish(Object fact) {
        if (!onMain()) {
            refuse("publish " + fact.getClass().getSimpleName());
            return;
        }
        queue.add(fact);
        if (depth == 0 && !draining) drain();
    }

    /** Whether a module's fact with an id outside its module throws (true: dev client, tests) or is logged and dropped. */
    public void strictOwnership(boolean strict) {
        this.strictOwnership = strict;
    }

    /**
     * Queues a fact a module publishes. Dropped (logged at debug once per type) while {@code owner} does not run (off,
     * unsatisfied or crashed). The fact's id must be in the owner's namespace and module ({@code drtcompanion:capture/...}
     * from {@code drtcompanion:capture}); a mismatch throws {@link IllegalArgumentException} when strict, else is logged and
     * dropped. The host publishes through {@link #publish(Object)}, which takes any id.
     */
    public void publishFrom(Id owner, Fact fact) {
        Id id = fact.id();
        if (!id.namespace().equals(owner.namespace()) || !id.module().equals(owner.module())) {
            String msg = owner + " may not publish " + id + ": a module's facts are in its own namespace and module";
            if (strictOwnership) throw new IllegalArgumentException(msg);
            LOG.error("fact-owner", "{}; dropped", msg);
            return;
        }
        if (!runs.test(owner)) {
            if (droppedLogged.add(fact.getClass().getName())) {
                LOG.debug("fact-dropped", () -> owner + " is not running; its " + id + " facts are dropped");
            }
            return;
        }
        publish(fact);
    }

    /** Delivers the queued facts breadth-first; a fact published while delivering goes to the end. Main thread. */
    public void drain() {
        if (draining || !onMain()) return;
        draining = true;
        try {
            Object fact;
            while ((fact = queue.poll()) != null) {
                Entry<?>[] subs = subscribers.get(fact.getClass());
                if (subs == null) continue;
                for (Entry<?> e : subs) {
                    if (e.removed || !runs.test(e.module)) continue;
                    try {
                        deliverFact(e, fact);
                    } catch (RuntimeException ex) {
                        LOG.error(
                                "fact-subscriber",
                                "{} failed on {}",
                                e.id,
                                fact.getClass().getSimpleName(),
                                ex);
                    }
                }
            }
        } finally {
            draining = false;
        }
    }

    @SuppressWarnings("unchecked")
    private static void deliverFact(Entry<?> e, Object fact) {
        ((Handler<Object>) e.handler).handle(fact);
    }

    /** The listener ids of {@code topic} in the order they run. */
    public List<String> ids(Topic<?> topic) {
        List<String> out = new ArrayList<>();
        Slot slot = slots.get(topic);
        if (slot != null) for (Entry<?>[] arr : slot.phases) for (Entry<?> e : arr) out.add(e.id);
        return out;
    }

    /** The listeners of {@code topic} in the order they run, with their phase and owner. */
    public List<String> describe(Topic<?> topic) {
        List<String> out = new ArrayList<>();
        Slot slot = slots.get(topic);
        if (slot != null) {
            for (Entry<?>[] arr : slot.phases) {
                for (Entry<?> e : arr) out.add(e.phase + " " + e.module.path() + " " + e.id);
            }
        }
        return out;
    }

    /** Every topic that has at least one listener. */
    public List<Topic<?>> topicsWithListeners() {
        List<Topic<?>> out = new ArrayList<>();
        slots.forEach((t, s) -> {
            for (Entry<?>[] arr : s.phases) {
                if (arr.length > 0) {
                    out.add(t);
                    return;
                }
            }
        });
        return out;
    }
}
