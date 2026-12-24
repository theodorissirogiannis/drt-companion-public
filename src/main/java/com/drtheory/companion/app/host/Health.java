package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.api.v0.Issue.Severity;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.diag.Diag;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Failures;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The open health issues of the mod: what the modules and the core report through {@code ctx.health()} and the host raises for a
 * crashed or unsatisfied module. An issue is open from {@link #raise} to {@link #clear}, listed by severity in Settings,
 * Diagnostics, and hidden while its owner does not run ({@code active}). A new issue is logged once as a {@code health}
 * diagnostic event and, when it is a warning or an error, announced once per launch through the toast sink (never chat). Raising an
 * open id again replaces it without a new log or toast. A condition is asked at most once a second by {@link #tick}.
 */
public final class Health {

    /** How often the conditions are asked. */
    public static final long CONDITION_MS = 1000;

    private record Condition(Id owner, BooleanSupplier failing, Supplier<Issue> issue) {}

    private final Predicate<Id> active;
    private final LongSupplier clock;
    private final Map<Id, Issue> open = new LinkedHashMap<>();
    private final Map<Id, Condition> conditions = new LinkedHashMap<>();
    private final Set<Id> announced = new HashSet<>();
    private volatile long version;
    private long lastTick = Long.MIN_VALUE;
    private Consumer<Issue> toasts = i -> {};

    /** {@code active} says whether a module runs (an issue of one that does not is hidden). */
    public Health(Predicate<Id> active, LongSupplier clock) {
        this.active = active;
        this.clock = clock;
    }

    /** Where a new warning or error is announced (the client entry point shows a toast). */
    public synchronized void toasts(Consumer<Issue> sink) {
        toasts = sink;
    }

    /** Opens {@code issue}, or replaces the open one with the same id. */
    public void raise(Issue issue) {
        Consumer<Issue> toast = null;
        synchronized (this) {
            boolean isNew = open.put(issue.id(), issue) == null;
            version++;
            if (isNew) {
                log("issue.raised", issue);
                if (issue.severity() != Severity.INFO && announced.add(issue.id()) && visible(issue)) toast = toasts;
            }
        }
        if (toast != null) {
            try {
                toast.accept(issue);
            } catch (RuntimeException | LinkageError e) {
                // no client yet: the issue stays listed
            }
        }
    }

    /** Closes the issue {@code id} (nothing happens when it is not open). */
    public synchronized void clear(Id id) {
        Issue gone = open.remove(id);
        if (gone == null) return;
        version++;
        log("issue.cleared", gone);
    }

    /** Closes every open issue whose id is under {@code prefix} ({@code drtcompanion:core/guard}), for the state a reset forgets. */
    public synchronized void clearUnder(Id prefix) {
        String p = prefix.path();
        for (Id id : new ArrayList<>(open.keySet()))
            if (id.namespace().equals(prefix.namespace())
                    && (id.path().equals(p) || id.path().startsWith(p + "/"))) clear(id);
    }

    /** Keeps {@code id} open while {@code failing} is true, asked by {@link #tick}. */
    public synchronized void condition(Id owner, Id id, BooleanSupplier failing, Supplier<Issue> issue) {
        conditions.put(id, new Condition(owner, failing, issue));
    }

    /** Asks the conditions of the modules that run, at most once a second; called on the game thread. */
    public void tick() {
        long now = clock.getAsLong();
        List<Map.Entry<Id, Condition>> due;
        synchronized (this) {
            if (lastTick != Long.MIN_VALUE && now - lastTick < CONDITION_MS) return;
            lastTick = now;
            due = new ArrayList<>(conditions.entrySet());
        }
        for (Map.Entry<Id, Condition> e : due) {
            Condition c = e.getValue();
            if (!active.test(c.owner())) continue;
            try {
                if (c.failing().getAsBoolean()) raise(c.issue().get());
                else clear(e.getKey());
            } catch (RuntimeException | LinkageError x) {
                Failures.skipped("health condition " + e.getKey(), x);
            }
        }
    }

    /** The open issues that show now, errors first, then in the order they opened. */
    public synchronized List<Issue> open() {
        List<Issue> out = new ArrayList<>();
        for (Issue i : open.values()) if (visible(i)) out.add(i);
        out.sort(Comparator.comparing(Issue::severity).reversed());
        return out;
    }

    /** The open issue {@code id} when it shows now, else null. */
    public synchronized @Nullable Issue get(Id id) {
        Issue i = open.get(id);
        return i != null && visible(i) ? i : null;
    }

    /** Changes with every raise and clear: a screen rebuilds its rows when it moves. */
    public long version() {
        return version;
    }

    /** Wakes the screens after a change that is not an issue (a module's state moved). */
    public synchronized void touch() {
        version++;
    }

    private boolean visible(Issue i) {
        return ModuleHost.CORE.equals(i.owner()) || active.test(i.owner());
    }

    private static void log(String event, Issue i) {
        Severity s = i.severity();
        Diag.emit(
                i.owner(),
                switch (s) {
                    case INFO -> com.drtheory.companion.core.diag.Severity.INFO;
                    case WARN -> com.drtheory.companion.core.diag.Severity.WARN;
                    case ERROR -> com.drtheory.companion.core.diag.Severity.ERROR;
                },
                "health",
                event,
                "{} ({})",
                null,
                i.id(),
                i.titleKey());
    }

    /** The registrar a module gets: it may report only under its own module. */
    public ModuleContext.Health forOwner(Id owner) {
        return new ModuleContext.Health() {
            @Override
            public void raise(Issue issue) {
                check(issue.owner(), issue.id());
                Health.this.raise(issue);
            }

            @Override
            public void clear(Id id) {
                check(owner, id);
                Health.this.clear(id);
            }

            @Override
            public void condition(Id id, BooleanSupplier failing, Supplier<Issue> issue) {
                check(owner, id);
                Health.this.condition(owner, id, failing, issue);
            }

            private void check(Id issueOwner, Id id) {
                if (!owner.equals(issueOwner) || !owner.module().equals(id.module())) {
                    throw new IllegalArgumentException(owner + " cannot report " + id + " owned by " + issueOwner);
                }
            }
        };
    }
}
