package com.drtheory.companion.feature.hud.tierlock;

/**
 * Counts items per tier (1 to 5) for a mini tracker. The tracker's icon is the item of the {@linkplain #predominant()
 * tier held most of}; on a tie the higher tier wins. Pure.
 */
final class TierTally {

    static final int MAX_TIER = 5;

    private final int[] counts = new int[MAX_TIER + 1];

    /** Adds {@code n} items of {@code tier}; a tier outside 1..5 counts in the total only (tier 0). */
    void add(int tier, int n) {
        if (n <= 0) return;
        counts[tier >= 1 && tier <= MAX_TIER ? tier : 0] += n;
    }

    int total() {
        int sum = 0;
        for (int c : counts) sum += c;
        return sum;
    }

    /** The tier with the most items (ties: the higher tier); 0 when no item has a known tier. */
    int predominant() {
        int best = 0, bestCount = 0;
        for (int t = 1; t <= MAX_TIER; t++) {
            if (counts[t] > 0 && counts[t] >= bestCount) {
                best = t;
                bestCount = counts[t];
            }
        }
        return best;
    }
}
