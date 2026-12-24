package com.drtheory.companion.core.event;

import org.jspecify.annotations.Nullable;

/**
 * A holder for an optional service one module offers another: the consumer asks {@link #get()} and copes with
 * {@code null} when the providing module is absent. Main thread only.
 */
public final class Service<T> {
    private @Nullable T instance;

    /** Sets the implementation (replacing any earlier one). */
    public void install(T impl) {
        instance = impl;
    }

    /** The implementation, or null when none is installed. */
    public @Nullable T get() {
        return instance;
    }

    /** Removes the implementation. */
    public void clear() {
        instance = null;
    }
}
