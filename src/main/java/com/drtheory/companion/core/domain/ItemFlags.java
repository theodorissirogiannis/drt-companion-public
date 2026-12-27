package com.drtheory.companion.core.domain;

/** The bits of an item's {@code dr:item_flags} number (pure): the ones the mod reads. */
public final class ItemFlags {

    /** Bound to its owner (cannot be traded). */
    public static final int UNTRADEABLE = 4;
    /** A duplicated item (the server's dupe marker). */
    public static final int DUPLICATED = 8;
    /** An Orb of Chaos was used on it. */
    public static final int CHAOS = 16;

    private ItemFlags() {}

    /** Whether {@code flags} has every bit of {@code bit}. */
    public static boolean has(long flags, int bit) {
        return (flags & bit) == bit;
    }
}
