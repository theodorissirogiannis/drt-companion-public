package com.drtheory.companion.core.wipe;

/**
 * Which rows the statistics count: the current (unarchived) data, or every wipe's. One switch for the Run history, Augments,
 * Orbing and Shops screens, kept while the game runs.
 */
public final class StatsScope {

    private static volatile boolean allWipes;

    private StatsScope() {}

    public static boolean allWipes() {
        return allWipes;
    }

    public static void setAllWipes(boolean on) {
        allWipes = on;
    }

    public static boolean toggle() {
        allWipes = !allWipes;
        return allWipes;
    }

    /** The button's text. */
    public static String label() {
        return allWipes ? "All wipes" : "Current wipe";
    }
}
