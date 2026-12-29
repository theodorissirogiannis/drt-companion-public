package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ui.UiNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the orbing panel's row set fixed while a run goes: each variable group of rows (roll rows, odds, estimate, log)
 * is padded with blank lines up to the most rows it has had since the run began, so an orb that changes how many rows a
 * group has only changes text, never the panel's height. The shape resets when the run stops, so the panel relayouts once.
 */
public final class RunShape {
    private static final Map<String, Integer> MAX = new HashMap<>();

    /** Call first when building a panel: a panel that is not running forgets the shape. */
    public static void begin(boolean running) {
        if (!running) MAX.clear();
    }

    /** Pads the group that began at index {@code start} of {@code c} to its largest size of this run (no-op when idle). */
    public static void fill(List<UiNode> c, String key, int start, boolean running) {
        fill(c, key, start, running, 0);
    }

    /** As {@link #fill(List, String, int, boolean)}, never below {@code least} rows (the log's full length). */
    public static void fill(List<UiNode> c, String key, int start, boolean running, int least) {
        if (!running) return;
        int n = c.size() - start;
        MAX.merge(key, least, Math::max);
        int max = MAX.merge(key, n, Math::max);
        for (int i = n; i < max; i++) c.add(UiNode.Line.of("", ""));
    }

    private RunShape() {}
}
