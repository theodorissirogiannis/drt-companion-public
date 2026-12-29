package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.event.EnchantFailed;
import com.drtheory.companion.core.domain.upgrade.UpgradeClassifier.Failure;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Pairs what is seen of the player's items (a held item that changed, an item that left, an Orb of Chaos used, a failure line)
 * into {@link UpgradeAttempt}s, with the timing windows. A held item that changed gives a success, a chaos improvement or a saved
 * item right away; an item that leaves counts only when a failure line or a used orb comes within {@link #WINDOW_MS} of it, so an
 * item that was moved, stored or dropped is not an attempt. Every method takes the time; the attempts go to the consumer given at
 * construction. Pure, single thread.
 */
public final class UpgradeWatch {

    /** How far a failure line or a used orb may be from the item leaving. */
    public static final long WINDOW_MS = 2000;

    /** How long an unused "FAILED but ... saved" line waits for an item change before it falls back to the last protected item. */
    public static final long SAVED_WAIT_MS = 600;

    private record Gone(String dupe, UpgradeItem item, long t, String snbt) {}

    private record Line(Failure failure, long t) {}

    private record Change(String dupe, UpgradeItem before, UpgradeItem after, long t) {}

    private final List<Gone> gone = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<Long> orbs = new ArrayList<>();
    /** Changes of a protected item that were no result yet (a saved line may follow). */
    private final List<Change> recent = new ArrayList<>();
    /** The protected items seen, by dupe id, in the order they got their protection. */
    private final Map<String, UpgradeItem> protectedItems = new LinkedHashMap<>();

    private final Consumer<UpgradeAttempt> sink;

    /** @param sink receives each attempt once it is settled */
    public UpgradeWatch(Consumer<UpgradeAttempt> sink) {
        this.sink = sink;
    }

    /** Forgets everything seen (a new character, a disconnect). */
    public void reset() {
        gone.clear();
        lines.clear();
        orbs.clear();
        recent.clear();
        protectedItems.clear();
    }

    /** A held item changed (same dupe id, other data). */
    public void changed(String dupe, UpgradeItem b, UpgradeItem a, long now) {
        changed(dupe, b, a, now, null);
    }

    /** A held item changed, with a snapshot of the resulting item when available. */
    public void changed(String dupe, UpgradeItem b, UpgradeItem a, long now, String snbt) {
        if (a.protectedItem()) {
            protectedItems.remove(dupe);
            protectedItems.put(dupe, a);
        }
        Line saved = nearest(Failure.SAVED, now);
        Optional<UpgradeAttempt> r = UpgradeClassifier.classify(
                id(dupe, now), now, b, a, saved == null ? Failure.NONE : Failure.SAVED, false, snbt);
        if (r.isPresent()) {
            // a chaos result is what the orb that was just used did: it can't also destroy another item
            if (r.get().kind() == UpgradeAttempt.Kind.CHAOS) claimOrb(now);
            if (r.get().outcome() == UpgradeAttempt.Outcome.SAVED) {
                lines.remove(saved);
                protectedItems.remove(dupe);
            }
            write(r);
        } else if (b.protectedItem() && a.level() == b.level()) {
            recent.add(new Change(dupe, b, a, now));
        }
    }

    /** A dupe item left the inventory (with no container open); {@code snbt} is its stored tag, kept on the loss row. */
    public void gone(String dupe, UpgradeItem item, long now, String snbt) {
        gone.add(new Gone(dupe, item, now, snbt));
    }

    /** The Orb of Chaos stacks lost an orb (with no container open). */
    public void orbUsed(long now) {
        orbs.add(now);
    }

    /** An enchant failure line. */
    public void onChat(EnchantFailed f, long now) {
        if (f.destroyed()) {
            lines.add(new Line(Failure.DESTROYED, now));
            return;
        }
        for (Change c : recent) {
            if (Math.abs(c.t() - now) > WINDOW_MS) continue;
            recent.remove(c);
            protectedItems.remove(c.dupe());
            write(UpgradeClassifier.classify(id(c.dupe(), c.t()), c.t(), c.before(), c.after(), Failure.SAVED, false));
            return;
        }
        lines.add(new Line(Failure.SAVED, now));
    }

    private Line nearest(Failure kind, long t) {
        Line best = null;
        for (Line l : lines)
            if (l.failure() == kind
                    && Math.abs(l.t() - t) <= WINDOW_MS
                    && (best == null || Math.abs(l.t() - t) < Math.abs(best.t() - t))) best = l;
        return best;
    }

    /** Uses up the orb timestamp nearest to {@code t} (within the window), if any. */
    private boolean claimOrb(long t) {
        Long best = null;
        for (Long o : orbs)
            if (Math.abs(o - t) <= WINDOW_MS && (best == null || Math.abs(o - t) < Math.abs(best - t))) best = o;
        return best != null && orbs.remove(best);
    }

    /** Settles the items that left: each takes the nearest unused failure line; old lines and orbs are dropped. */
    public void tick(long now) {
        List<Gone> ready = new ArrayList<>();
        for (Gone g : gone) if (now - g.t() >= WINDOW_MS) ready.add(g);
        gone.removeAll(ready);
        for (Gone g : ready) {
            Line used = nearest(Failure.DESTROYED, g.t());
            boolean orb = claimOrb(g.t());
            lines.remove(used);
            write(UpgradeClassifier.classify(
                    id(g.dupe(), g.t()),
                    g.t(),
                    g.item(),
                    null,
                    used == null ? Failure.NONE : Failure.DESTROYED,
                    orb,
                    g.snbt()));
        }
        settleSaved(now);
        lines.removeIf(l -> now - l.t() > 4 * WINDOW_MS);
        recent.removeIf(c -> now - c.t() > 4 * WINDOW_MS);
        orbs.removeIf(o -> now - o > 4 * WINDOW_MS);
    }

    /**
     * A saved line that no item change claimed (the item looks the same): it belongs to the protected item that got its protection
     * last, which stays at its level.
     */
    private void settleSaved(long now) {
        for (Line l : new ArrayList<>(lines)) {
            if (l.failure() != Failure.SAVED || now - l.t() < SAVED_WAIT_MS || protectedItems.isEmpty()) continue;
            String dupe = null;
            for (String d : protectedItems.keySet()) dupe = d;
            UpgradeItem it = protectedItems.remove(dupe);
            lines.remove(l);
            write(UpgradeClassifier.classify(id(dupe, l.t()), l.t(), it, it, Failure.SAVED, false));
        }
    }

    private static String id(String dupe, long t) {
        return dupe + "/" + t;
    }

    private void write(Optional<UpgradeAttempt> a) {
        a.ifPresent(sink);
    }
}
