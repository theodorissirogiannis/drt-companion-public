package com.drtheory.companion.feature.shopping;

/** The "Seen" time filter of the Shops tab (pure): how far back an item must have been seen to be listed and counted. */
public enum ShopPeriod {
    ANY("Any time", 0),
    DAY("Last 24 hours", 24L * 3_600_000),
    THREE_DAYS("Last 3 days", 3 * 24L * 3_600_000),
    WEEK("Last 7 days", 7 * 24L * 3_600_000),
    MONTH("Last 30 days", 30 * 24L * 3_600_000);

    public final String label;
    public final long ms;

    ShopPeriod(String label, long ms) {
        this.label = label;
        this.ms = ms;
    }

    /** The earliest time that still counts at {@code now} (0 for any time). */
    public long since(long now) {
        return ms == 0 ? 0 : now - ms;
    }
}
