package com.drtheory.companion.feature.augment;

/** The three parts of the Augments screen, in the order of the segmented control at its top. */
public enum AugmentPage {
    ODDS("Odds"),
    STATS("Statistics"),
    RUNS("Runs");

    public final String label;

    AugmentPage(String label) {
        this.label = label;
    }

    /**
     * The part shown on opening: Odds when a smith's item has been seen this session (the odds are what you want
     * next to the smith), else Statistics when anything was augmented, else Odds (its hint says how to start).
     */
    public static AugmentPage defaultFor(boolean itemSeen, boolean anyRolls) {
        if (itemSeen) return ODDS;
        return anyRolls ? STATS : ODDS;
    }
}
