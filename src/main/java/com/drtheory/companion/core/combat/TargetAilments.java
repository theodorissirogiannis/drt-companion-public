package com.drtheory.companion.core.combat;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Which of your ailments (slow, chill, poison, ...) are on which target, from your own notices: each is kept for {@link #WINDOW} ms.
 * The combat tracker writes it; other features read it through the core, so they need not know the combat module. A target is
 * the entity's UUID string where known, else its name. Pure; the times are the caller's clock (wall milliseconds in the game).
 */
public final class TargetAilments {

    /** How long a notice of your ailment on a target counts. */
    public static final long WINDOW = 8000;

    private final Map<String, Long> until = new HashMap<>();

    /** Your ailment {@code p} is on {@code target} from {@code now} for {@link #WINDOW} ms. */
    public void mark(String target, Proc p, long now) {
        until.put(key(target, p), now + WINDOW);
    }

    /** Whether your ailment {@code p} is on {@code target} at {@code now}. */
    public boolean has(String target, Proc p, long now) {
        Long u = until.get(key(target, p));
        return u != null && now < u;
    }

    /** Whether any of your ailments {@code ps} is on {@code target} at {@code now}. */
    public boolean hasAny(String target, long now, Proc... ps) {
        for (Proc p : ps) if (has(target, p, now)) return true;
        return false;
    }

    /** Your ailments on {@code target} at {@code now}. */
    public Set<Proc> on(String target, long now) {
        Set<Proc> out = EnumSet.noneOf(Proc.class);
        for (Proc p : Proc.values()) if (has(target, p, now)) out.add(p);
        return out;
    }

    /** Forgets every target (a world change). */
    public void clear() {
        until.clear();
    }

    private static String key(String target, Proc p) {
        return target + "|" + p.key();
    }
}
