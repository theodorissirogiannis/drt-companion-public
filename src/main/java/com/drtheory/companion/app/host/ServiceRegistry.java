package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.id.Id;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** The services of the modules, owner-tracked: a module's services can be removed as one, and are visible only while it is active. */
final class ServiceRegistry {

    private record Entry(Id owner, Object impl) {}

    private final Map<Class<?>, Entry> entries = new HashMap<>();
    private final Predicate<Id> active;

    ServiceRegistry(Predicate<Id> active) {
        this.active = active;
    }

    /** The services API a module sees while it registers. */
    ModuleContext.Services forOwner(Id owner) {
        return new ModuleContext.Services() {
            @Override
            public <T> void provide(Class<T> type, T impl) {
                Entry old = entries.putIfAbsent(type, new Entry(owner, impl));
                if (old != null) {
                    throw new IllegalStateException(type.getName() + " is already provided by " + old.owner());
                }
            }

            @Override
            public <T> ServiceRef<T> ref(Class<T> type) {
                return () -> find(type);
            }
        };
    }

    /** Removes everything {@code owner} provided (a crashed or unsatisfied module). */
    void removeOwner(Id owner) {
        entries.values().removeIf(e -> e.owner().equals(owner));
    }

    private <T> @Nullable T find(Class<T> type) {
        Entry e = entries.get(type);
        return e != null && active.test(e.owner()) ? type.cast(e.impl()) : null;
    }
}
