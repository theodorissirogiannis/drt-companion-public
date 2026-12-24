package com.drtheory.companion.api.v0;

/**
 * The phases an input row runs in, in this order, whatever the order the rows were registered in: every {@link #GUARD}
 * row of a record type runs before any {@link #MODIFY} row, and so on. Within a phase the host's own rows come first,
 * then the modules' rows in registration order. A row that consumes the input ends the run. Experimental (API v0).
 */
public enum InputPhase {
    /** Guards that may cancel the input (an item lock). */
    GUARD,
    /** Rows that note or change the input before the default handling. */
    MODIFY,
    /** The default handling; may consume. */
    DEFAULT,
    /** Rows that only look. */
    MONITOR
}
