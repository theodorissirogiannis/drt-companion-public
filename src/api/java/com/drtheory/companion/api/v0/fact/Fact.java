package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * A typed piece of Dungeon Realms knowledge published on the dispatcher. Each type has a stable {@link #id()} and a
 * {@link #version()} that is raised when its fields change meaning; both are constants, so reading them allocates
 * nothing.
 */
public interface Fact {
    /** The stable id of this fact type, {@code drtcompanion:<module>/<name>}. */
    Id id();

    /** The version of this fact type's fields. */
    int version();
}
