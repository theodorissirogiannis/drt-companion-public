package com.drtheory.companion.core.domain.stats;

/** Which kill a picked-up item belongs to: its spawn time and place against the kill's (pure). */
public final class KillLink {

    /** How far apart the item's spawn and the kill may be, ms. */
    public static final long SPAWN_WINDOW_MS = 1500;
    /** How far from the kill the item may lie, blocks (horizontal). */
    public static final double MAX_DISTANCE = 6;
    /** One game tick, ms. */
    public static final long TICK_MS = 50;
    /** An Item Find proc line comes this long before the kill, ms. */
    public static final long PROC_BEFORE_MS = 1000;
    /** An Item Find proc line comes this long after the kill, ms. */
    public static final long PROC_AFTER_MS = 500;

    private KillLink() {}

    /** When the item entity spawned: the pickup time minus the ticks it lay on the ground. */
    public static long spawnTime(long pickupT, int groundAgeTicks) {
        return pickupT - groundAgeTicks * TICK_MS;
    }

    /** Whether the item that spawned at the pickup time minus its age, at ({@code itemX}, {@code itemZ}), belongs to the kill. */
    public static boolean belongs(
            long killT, double killX, double killZ, long pickupT, int groundAgeTicks, double itemX, double itemZ) {
        if (Math.abs(spawnTime(pickupT, groundAgeTicks) - killT) > SPAWN_WINDOW_MS) return false;
        return Math.hypot(itemX - killX, itemZ - killZ) <= MAX_DISTANCE;
    }

    /** Whether an Item Find proc line at {@code procT} belongs to the kill at {@code killT}. */
    public static boolean itemFindLinked(long procT, long killT) {
        return procT >= killT - PROC_BEFORE_MS && procT <= killT + PROC_AFTER_MS;
    }
}
