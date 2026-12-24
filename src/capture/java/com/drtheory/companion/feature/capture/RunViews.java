package com.drtheory.companion.feature.capture;

import java.util.List;

/**
 * An extension point of the run browser: another module (the Dungeon module) provides this service and the browser draws the
 * lines it returns for the selected run above the plain "Details". The lines carry colour codes like
 * {@code RunDetails.lines}; an empty line is a gap and an empty list adds nothing. With no provider the browser looks as it
 * always did.
 */
public interface RunViews {

    /** The view lines of {@code run} (called while the browser draws, so it keeps its own cache). */
    List<String> lines(RunStore.Entry run);
}
