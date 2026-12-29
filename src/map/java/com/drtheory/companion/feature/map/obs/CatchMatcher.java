package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.feature.map.obs.api.Pending;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Joins each catch message to the tropical fish that went {@code removed} within {@value #WINDOW_MS} ms before or after
 * it and within {@value #RADIUS} blocks of the player (the logs: 18 of 18 catches removed exactly one fish within
 * 1.0 s). A removal serves one catch. A catch with no removal after the window is reported unmatched. Pure; time is
 * passed in so it can be tested.
 */
public final class CatchMatcher {

    public static final long WINDOW_MS = 1500L;
    public static final double RADIUS = 8.0;

    /** A fish that vanished from the client at its last position. */
    public record Removal(String uuid, double x, double y, double z, long t) {}

    /** A resolved catch: {@code fish} is null when no removal matched. The player position is where they stood at the message. */
    public record Result(CatchParser.Catch catchLine, long t, double px, double py, double pz, Removal fish) {}

    private record Pending(CatchParser.Catch c, long t, double px, double py, double pz) {}

    private final List<Removal> removals = new ArrayList<>();
    private final List<Pending> pending = new ArrayList<>();

    public void addRemoval(Removal r) {
        removals.add(r);
    }

    public void addCatch(CatchParser.Catch c, long t, double px, double py, double pz) {
        pending.add(new Pending(c, t, px, py, pz));
    }

    /** Resolves what can be resolved at {@code now}: matched catches at once, the rest once the window has passed. */
    public List<Result> step(long now) {
        List<Result> out = new ArrayList<>();
        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            Removal best = null;
            for (Removal r : removals) {
                if (Math.abs(r.t() - p.t()) > WINDOW_MS) continue;
                double dx = r.x() - p.px(), dy = r.y() - p.py(), dz = r.z() - p.pz();
                if (dx * dx + dy * dy + dz * dz > RADIUS * RADIUS) continue;
                if (best == null || Math.abs(r.t() - p.t()) < Math.abs(best.t() - p.t())) best = r;
            }
            if (best != null) {
                removals.remove(best);
                out.add(new Result(p.c(), p.t(), p.px(), p.py(), p.pz(), best));
                it.remove();
            } else if (now - p.t() > WINDOW_MS) {
                out.add(new Result(p.c(), p.t(), p.px(), p.py(), p.pz(), null));
                it.remove();
            }
        }
        removals.removeIf(r -> now - r.t() > 2 * WINDOW_MS);
        return out;
    }

    public void clear() {
        removals.clear();
        pending.clear();
    }
}
