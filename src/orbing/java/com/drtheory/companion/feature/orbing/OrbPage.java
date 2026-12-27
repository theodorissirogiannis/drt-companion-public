package com.drtheory.companion.feature.orbing;

/** The three parts of the Orbing screen, in the order of the segmented control at its top. */
public enum OrbPage {
    ODDS("Odds"),
    STATS("Statistics"),
    RUNS("Runs");

    public final String label;

    OrbPage(String label) {
        this.label = label;
    }
}
