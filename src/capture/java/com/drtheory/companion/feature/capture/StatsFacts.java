package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.stats.KillKinds;
import com.drtheory.companion.core.domain.stats.KillLink;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootFacts.Category;
import com.drtheory.companion.core.domain.stats.LootFacts.ItemFromKill;
import com.drtheory.companion.core.domain.stats.LootFacts.MobKill;
import com.drtheory.companion.platform.input.Inputs;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * Announces the {@link LootFacts} the Statistics module counts. Keeps the last minute of your kills (an item may lie on the ground a while before you pick it up) and Item Find proc lines, so an
 * item picked up links to the kill it spawned from (by its spawn time and place), not to the latest kill.
 */
public final class StatsFacts {

    /** How long a kill or an Item Find line stays linkable, ms. */
    static final long KEEP_MS = 60_000;

    private static final Deque<MobKill> KILLS = new ArrayDeque<>();
    private static final Deque<Long> ITEM_FINDS = new ArrayDeque<>();

    private StatsFacts() {}

    /** Publishes a fact on the dispatcher. */
    public static void publish(LootFacts fact) {
        Inputs.dispatcher().publish(fact);
    }

    /** Forgets the kills and procs (a new world, tests). */
    public static synchronized void reset() {
        KILLS.clear();
        ITEM_FINDS.clear();
    }

    /** One kill of yours: published, and kept for the items that come from it. */
    public static void kill(
            long t, String dim, int tier, String name, double x, double z, boolean elite, boolean named) {
        MobKill k = new MobKill(t, dim, tier, name, x, z, elite, named, KillKinds.of(dim, name));
        synchronized (StatsFacts.class) {
            prune(t);
            KILLS.addLast(k);
        }
        publish(k);
    }

    /** An Item Find proc line at {@code t}. */
    public static synchronized void itemFindLine(long t) {
        prune(t);
        ITEM_FINDS.addLast(t);
    }

    /**
     * An item picked up at {@code pickupT} after lying {@code groundAgeTicks} ticks at ({@code x}, {@code z}): published as coming from the
     * kill whose time and place fit its spawn (the newest such kill), with the Item Find flag. Nothing is published when no kill fits.
     *
     * @return whether a kill fitted
     */
    public static boolean itemPickedUp(
            long pickupT,
            int groundAgeTicks,
            double x,
            double z,
            Category category,
            int tier,
            String name,
            boolean mythic) {
        return itemPickedUp(pickupT, groundAgeTicks, x, z, category, tier, name, mythic, 1);
    }

    public static boolean itemPickedUp(
            long pickupT,
            int groundAgeTicks,
            double x,
            double z,
            Category category,
            int tier,
            String name,
            boolean mythic,
            int amount) {
        ItemFromKill fact;
        synchronized (StatsFacts.class) {
            prune(pickupT);
            MobKill from = null;
            Iterator<MobKill> it = KILLS.descendingIterator();
            while (it.hasNext()) {
                MobKill k = it.next();
                if (KillLink.belongs(k.t(), k.x(), k.z(), pickupT, groundAgeTicks, x, z)) {
                    from = k;
                    break;
                }
            }
            if (from == null) return false;
            boolean itemFind = false;
            for (long p : ITEM_FINDS) itemFind |= KillLink.itemFindLinked(p, from.t());
            fact = new ItemFromKill(pickupT, from.t(), category, tier, name, itemFind, mythic, amount);
        }
        publish(fact);
        return true;
    }

    private static void prune(long now) {
        while (!KILLS.isEmpty() && now - KILLS.peekFirst().t() > KEEP_MS) KILLS.removeFirst();
        while (!ITEM_FINDS.isEmpty() && now - ITEM_FINDS.peekFirst() > KEEP_MS) ITEM_FINDS.removeFirst();
    }

    /** A proc line: Item Find also marks the kill's items. */
    public static void proc(long t, ProcKind kind, int amount, String what) {
        if (kind == ProcKind.ITEM_FIND) itemFindLine(t);
        publish(new LootFacts.Proc(t, kind, amount, what == null ? "" : what));
    }
}
