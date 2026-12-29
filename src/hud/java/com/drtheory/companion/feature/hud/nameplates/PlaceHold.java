package com.drtheory.companion.feature.hud.nameplates;

import org.jspecify.annotations.Nullable;

/**
 * The place name a far member's line shows. A name found by triangulation is rough, so the line changes at most once per
 * {@link #HOLD_MS}: a different name must be the estimate at two checks in a row. An exact placement shows at once. Pure.
 */
final class PlaceHold {

    /** Milliseconds between two checks of the shown place name. */
    static final long HOLD_MS = 8_000;

    private @Nullable String shown;
    private @Nullable String pending;
    private long checkedAt;

    @Nullable
    String shown() {
        return shown;
    }

    /** Whether {@link #update} would look at its candidate now. */
    boolean due(long now) {
        return shown == null || now < checkedAt || now - checkedAt >= HOLD_MS;
    }

    /** Drops the shown name at once: the member moved, so the name says nothing now. The 8 s hold is for changes between estimates. */
    void clear() {
        shown = null;
        pending = null;
    }

    /** Shows an exactly placed member's name (or nothing) at once. */
    @Nullable
    String exact(long now, @Nullable String line) {
        shown = line;
        pending = null;
        checkedAt = now;
        return shown;
    }

    /** Takes the estimate's name ({@code candidate}, null while there is none) at a check and returns the name to show. */
    @Nullable
    String update(long now, @Nullable String candidate) {
        if (!due(now)) return shown;
        if (shown == null) {
            if (candidate != null) {
                shown = candidate;
                checkedAt = now;
            }
            return shown;
        }
        checkedAt = now;
        if (candidate == null || candidate.equals(shown)) pending = null;
        else if (candidate.equals(pending)) {
            shown = candidate;
            pending = null;
        } else pending = candidate;
        return shown;
    }
}
