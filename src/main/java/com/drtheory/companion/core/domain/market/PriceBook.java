package com.drtheory.companion.core.domain.market;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The median shop price of an item type at a tier, from the listings the player has seen in shops (pure). Features that
 * read prices (the orbing planner) ask the book; the shopping module fills it from its history. A listing counts once per
 * price it was seen at; an observation older than {@link #STALE_DAYS} days is ignored, so a price that the market left long
 * ago does not set the planner's default. Thread-safe.
 */
public final class PriceBook {

    /** Observations older than this many days are left out of every median. */
    public static final int STALE_DAYS = 30;

    private static final long DAY_MS = 86_400_000L;

    /** The median of the fresh observations of a (type, tier), how many there were and when the newest was seen (epoch ms). */
    public record Quote(double median, int samples, long newest) {}

    private record Obs(int price, long t) {}

    private final Map<String, Map<String, Obs>> buckets = new HashMap<>();

    private static String bucket(String typeId, int tier) {
        return typeId + "@" + tier;
    }

    /**
     * Records that listing {@code listingKey} was seen at {@code price} (gems) at time {@code t} (epoch ms). Seeing the same
     * listing at the same price again only refreshes its time; prices of 0 or less are ignored.
     */
    public synchronized void observe(String typeId, int tier, String listingKey, int price, long t) {
        if (price <= 0 || tier <= 0) return;
        buckets.computeIfAbsent(bucket(typeId, tier), k -> new HashMap<>())
                .merge(listingKey + "|" + price, new Obs(price, t), (a, b) -> a.t >= b.t ? a : b);
    }

    /** The quote for {@code typeId} at {@code tier} as of {@code now}, empty when no observation is fresh. */
    public synchronized Optional<Quote> price(String typeId, int tier, long now) {
        Map<String, Obs> b = buckets.get(bucket(typeId, tier));
        if (b == null) return Optional.empty();
        long from = now - STALE_DAYS * DAY_MS;
        List<Integer> prices = new ArrayList<>();
        long newest = 0;
        for (Obs o : b.values()) {
            if (o.t < from) continue;
            prices.add(o.price);
            newest = Math.max(newest, o.t);
        }
        if (prices.isEmpty()) return Optional.empty();
        prices.sort(Integer::compare);
        int n = prices.size();
        double median = n % 2 == 1 ? prices.get(n / 2) : (prices.get(n / 2 - 1) + prices.get(n / 2)) / 2.0;
        return Optional.of(new Quote(median, n, newest));
    }

    public synchronized boolean isEmpty() {
        return buckets.isEmpty();
    }

    public synchronized void clear() {
        buckets.clear();
    }
}
