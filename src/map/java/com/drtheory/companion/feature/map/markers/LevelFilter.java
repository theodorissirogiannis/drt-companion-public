package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import java.util.List;

/**
 * The level ranges of the Mobs and Elites flyouts (1 .. {@value SpawnLevels#MAX_LEVEL}), one range each. A spawn area shows when its level
 * range ({@link SpawnLevels}) overlaps its group's range. At full range everything shows, areas with an unknown level included; once a range is
 * narrowed that group's unknown ones are hidden. A world the level data does not cover (the dungeons) is not filtered. Combines with the kind
 * and tier switches (an area must pass both). The same ranges apply to the minimap: this filter is not reached by
 * {@link MarkerFilter#withoutFilters}. Held statically like {@link ChestKeyFilter}, and bumps {@link MarkerFilter#version()} so caches rebuild. Pure.
 */
public final class LevelFilter {

    private static final int MIN = SpawnLevels.MIN_LEVEL, MAX = SpawnLevels.MAX_LEVEL;
    private static final int[] LO = {MIN, MIN}, HI = {MAX, MAX};

    private static int idx(MarkerGroup g) {
        if (g == MarkerGroup.MOBS) return 0;
        if (g == MarkerGroup.ELITES) return 1;
        throw new IllegalArgumentException("no level range for " + g);
    }

    /** Whether the group has a level range (Mobs and Elites). */
    public static boolean has(MarkerGroup g) {
        return g == MarkerGroup.MOBS || g == MarkerGroup.ELITES;
    }

    public static synchronized int lo(MarkerGroup g) {
        return LO[idx(g)];
    }

    public static synchronized int hi(MarkerGroup g) {
        return HI[idx(g)];
    }

    public static synchronized void set(MarkerGroup g, int lo, int hi) {
        int i = idx(g), l = clamp(lo), h = clamp(hi);
        if (l > h) l = h;
        if (l != LO[i] || h != HI[i]) {
            LO[i] = l;
            HI[i] = h;
            MarkerFilter.touch();
        }
    }

    public static synchronized boolean narrowed(MarkerGroup g) {
        int i = idx(g);
        return LO[i] > MIN || HI[i] < MAX;
    }

    /** Whether any range is narrowed. */
    public static synchronized boolean narrowed() {
        return narrowed(MarkerGroup.MOBS) || narrowed(MarkerGroup.ELITES);
    }

    /** One group's range back to full. */
    public static synchronized void reset(MarkerGroup g) {
        set(g, MIN, MAX);
    }

    /** Both ranges back to full. */
    public static synchronized void reset() {
        reset(MarkerGroup.MOBS);
        reset(MarkerGroup.ELITES);
    }

    /**
     * Whether a spawn area of that group with those tier ranges (empty: unknown) passes in that world: always when the group's range is full or
     * the world has no level data; else when any of its tier ranges overlaps the slider (not their hull: a gap between tiers does not count;
     * an unknown level fails).
     */
    public static synchronized boolean accepts(String world, MarkerGroup g, List<SpawnLevels.Tiered> ranges) {
        int i = idx(g);
        if (!narrowed(g) || !SpawnLevels.appliesTo(world)) return true;
        return SpawnLevels.overlaps(ranges, LO[i], HI[i]);
    }

    /** The label of a range: "62" for one level, "40 - 70" otherwise. */
    public static String text(int lo, int hi) {
        return lo == hi ? Integer.toString(lo) : lo + " - " + hi;
    }

    private static int clamp(int v) {
        return Math.max(MIN, Math.min(MAX, v));
    }

    private LevelFilter() {}
}
