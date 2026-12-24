package com.drtheory.companion.core.event;

import com.drtheory.companion.core.id.Id;

/** A registered listener: who owns it, its local id, and how to remove it. */
public interface ListenerHandle {

    /** The module that registered the listener. */
    Id owner();

    /** The listener's name within its topic (unique per owner is not required; it is for logs and order tests). */
    String id();

    /** Removes the listener; safe to call twice and from inside a dispatch (it does not run again). */
    void remove();
}
