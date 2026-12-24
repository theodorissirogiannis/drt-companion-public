package com.drtheory.companion.api.v0;

import org.jspecify.annotations.Nullable;

/** A late-bound reference to a service another module provides. */
public interface ServiceRef<T> {

    /** The service, or null while its providing module is not active (or does not exist). Ask again each time. */
    @Nullable
    T find();
}
