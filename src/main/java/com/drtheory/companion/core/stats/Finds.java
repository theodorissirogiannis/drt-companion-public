package com.drtheory.companion.core.stats;

/** The Item, Gem and Key Find of the player in percent, at the moment a kill is counted. Pure. */
public record Finds(double item, double gem, double key) {

    /** No Find: every weight is 1. */
    public static final Finds NONE = new Finds(0, 0, 0);

    /** How much more often an Item Find reroll hits: {@code 1 + item/100}. */
    public double itemWeight() {
        return 1 + Math.max(0, item) / 100;
    }

    public double gemWeight() {
        return 1 + Math.max(0, gem) / 100;
    }

    public double keyWeight() {
        return 1 + Math.max(0, key) / 100;
    }
}
