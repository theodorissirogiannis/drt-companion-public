package com.drtheory.companion.app.host;

/** The lifecycle of a module: DISCOVERED, then DISABLED, UNSATISFIED or CRASHED, or REGISTERED, then ACTIVE. */
public enum ModuleState {
    DISCOVERED,
    DISABLED,
    UNSATISFIED,
    REGISTERED,
    ACTIVE,
    CRASHED
}
