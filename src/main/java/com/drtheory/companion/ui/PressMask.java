package com.drtheory.companion.ui;

/**
 * Bookkeeping of mouse presses the panels swallowed (pure bit mask by button). A press that was ours (a click on the panel or in one of its
 * text boxes) must have its release swallowed too: with a stack on the cursor a release outside the container is a click on slot -999 and
 * throws the stack.
 */
public final class PressMask {

    /** The mask after a press of {@code button}: the bit is set when the press was ours, cleared when it was not. */
    public static int press(int mask, int button, boolean ours) {
        return ours ? mask | (1 << button) : mask & ~(1 << button);
    }

    /** Whether the release of {@code button} belongs to a swallowed press. */
    public static boolean swallows(int mask, int button) {
        return (mask & (1 << button)) != 0;
    }

    /** The mask after the release of {@code button}. */
    public static int release(int mask, int button) {
        return mask & ~(1 << button);
    }

    private PressMask() {}
}
