package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.feature.map.obs.chests.api.ChestKeys;

/**
 * The two range filters of the Chests menu: the mob count (1..25) and the key chance (the steps of {@link ChestKeys#CHANCE_STEPS}), each
 * with a low and a high end. They combine with the type / tier switches (a chest must pass both). At full range every chest shows, with
 * or without key data; once a range is narrowed a chest with no data (or, for the chance, no known chance) is hidden. The same ends apply to
 * the minimap: this filter is not reached by {@link MarkerFilter#withoutFilters}. Held statically like {@link MarkerFilter}, which it bumps
 * ({@code version}) so overlay caches rebuild. Pure (no Minecraft types).
 */
public final class ChestKeyFilter {

    private static int countLo = ChestKeys.MIN_COUNT, countHi = ChestKeys.MAX_COUNT;
    private static int chanceLo = 0, chanceHi = ChestKeys.chanceSteps().length - 1;

    public static final int CHANCE_N = ChestKeys.chanceSteps().length;

    public static synchronized int countLo() {
        return countLo;
    }

    public static synchronized int countHi() {
        return countHi;
    }

    /** The low end of the chance range, as an index into {@link ChestKeys#CHANCE_STEPS}. */
    public static synchronized int chanceLo() {
        return chanceLo;
    }

    public static synchronized int chanceHi() {
        return chanceHi;
    }

    public static synchronized void setCount(int lo, int hi) {
        int l = clamp(lo, ChestKeys.MIN_COUNT, ChestKeys.MAX_COUNT),
                h = clamp(hi, ChestKeys.MIN_COUNT, ChestKeys.MAX_COUNT);
        if (l > h) l = h;
        if (l != countLo || h != countHi) {
            countLo = l;
            countHi = h;
            MarkerFilter.touch();
        }
    }

    public static synchronized void setChance(int lo, int hi) {
        int l = clamp(lo, 0, CHANCE_N - 1), h = clamp(hi, 0, CHANCE_N - 1);
        if (l > h) l = h;
        if (l != chanceLo || h != chanceHi) {
            chanceLo = l;
            chanceHi = h;
            MarkerFilter.touch();
        }
    }

    public static synchronized boolean countNarrowed() {
        return countLo > ChestKeys.MIN_COUNT || countHi < ChestKeys.MAX_COUNT;
    }

    public static synchronized boolean chanceNarrowed() {
        return chanceLo > 0 || chanceHi < CHANCE_N - 1;
    }

    /** Whether either range is narrowed. */
    public static synchronized boolean narrowed() {
        return countNarrowed() || chanceNarrowed();
    }

    /** Both ranges back to full. */
    public static synchronized void reset() {
        setCount(ChestKeys.MIN_COUNT, ChestKeys.MAX_COUNT);
        setChance(0, CHANCE_N - 1);
    }

    /** Whether a chest with that key data (null: none) passes both ranges. */
    public static synchronized boolean accepts(ChestKeys.Key k) {
        if (!narrowed()) return true;
        if (k == null) return false;
        if (countNarrowed()) {
            int n = Math.min(k.count(), ChestKeys.MAX_COUNT); // observed counts can exceed the slider's top
            if (n < countLo || n > countHi) return false;
        }
        if (chanceNarrowed()) {
            if (!k.chanceKnown()) return false; // listed: no chance; observed: fewer than VaultKeyStats.MIN_KILLS kills
            int s = ChestKeys.stepOf(k.percent());
            if (s < chanceLo || s > chanceHi) return false;
        }
        return true;
    }

    /** The label of the count range: "8" for one value, "3 - 12" otherwise. */
    public static String countText(int lo, int hi) {
        return lo == hi ? Integer.toString(lo) : lo + " - " + hi;
    }

    /** The label of the chance range in percent: "10%" for one value, "5% - 20%" otherwise. */
    public static String chanceText(int lo, int hi) {
        String a = ChestKeys.percentText(ChestKeys.chanceSteps()[lo]) + "%";
        return lo == hi ? a : a + " - " + ChestKeys.percentText(ChestKeys.chanceSteps()[hi]) + "%";
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private ChestKeyFilter() {}
}
