package com.drtheory.companion.core.diag;

/** The severity of a {@link DiagEvent}: the OpenTelemetry names and numbers. */
public enum Severity {
    DEBUG(5),
    INFO(9),
    WARN(13),
    ERROR(17);

    private final int number;

    Severity(int number) {
        this.number = number;
    }

    /** The OpenTelemetry severity number. */
    public int number() {
        return number;
    }

    /** True for WARN and ERROR: the events the error ring and the file always keep. */
    public boolean atLeastWarn() {
        return this.number >= WARN.number;
    }
}
