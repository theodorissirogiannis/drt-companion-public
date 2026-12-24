package com.drtheory.companion.core.event;

/**
 * The phases an input passes through, in this order. Within a phase the listeners run in registration order. A consumed
 * input ends the run: no later listener of any phase sees it.
 */
public enum Phase {
    /** Guards that may cancel the input (protection). */
    GUARD,
    /** Listeners that note or change the input before the default handling. */
    MODIFY,
    /** The default handling; may consume. */
    DEFAULT,
    /** Observers that only look. */
    MONITOR
}
