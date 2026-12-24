package com.drtheory.companion.api.v0;

/** What the host does with an input row that throws. Experimental (API v0). */
public enum InputFailure {
    /** The throw is logged and the input goes on to the later rows; repeated failures switch the row off. */
    PASS,
    /**
     * The throw consumes the input (fail closed: a guard that cannot decide refuses). The row is never switched off, and
     * it stays registered when its module crashes later in {@code register} or is left unsatisfied (it runs only
     * while the player's switch for the module is on).
     */
    CANCEL
}
