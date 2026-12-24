package com.drtheory.companion.platform.hudtext;

/** The smallest rift / gateway tier that gets a waypoint, as a service the event module provides (the map asks for it). */
@FunctionalInterface
public interface EventMinTier {

    /** The default while the event module is absent: every tier. */
    int DEFAULT = 1;

    /** The tier, 1 (Lesser) to 5. */
    int get();
}
