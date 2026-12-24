package com.drtheory.companion.api.v0;

/** When a tick contribution runs. Experimental (API v0). */
public enum TickGate {
    /** Every client tick. */
    NONE,
    /** Unless "Pause world sampling" is on; the switch is read once per tick, before the first gated entry. */
    SAMPLING,
    /** Once every 200 game ticks, while a world is loaded. */
    EVERY_200
}
