package com.drtheory.companion.feature.map.obs;

/** A button that needs a second click within {@value #WINDOW_MS} ms to count (the Dev view's Clear). Pure. */
public final class ClickConfirm {

    public static final long WINDOW_MS = 4000L;
    private long armedAt = Long.MIN_VALUE;

    /** True when this click confirms a first one; otherwise arms the button and returns false. */
    public boolean click(long now) {
        if (armed(now)) {
            armedAt = Long.MIN_VALUE;
            return true;
        }
        armedAt = now;
        return false;
    }

    /** Whether a first click is waiting for its confirmation (the button shows "Confirm?"). */
    public boolean armed(long now) {
        return armedAt != Long.MIN_VALUE && now - armedAt <= WINDOW_MS;
    }

    public void reset() {
        armedAt = Long.MIN_VALUE;
    }
}
