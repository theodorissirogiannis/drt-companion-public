package com.drtheory.companion.core.config;

import com.drtheory.companion.core.domain.OrbType;

/**
 * Settings → Orbing: the buff minimum per orb type (the guild village Enchanter's "Orb of Reforging / Divinity Buff"
 * level 0 / 1 / 2 = 0 / 15 / 30 %, D4) and the default orb limit. The limits are stored in {@code drtcompanion.json} section "orbing"; the minimums are what the Enchanter sold the player, so they are game data ({@code state/orbing.json}).
 */
public final class OrbSettings {

    /** The Enchanter's minimum levels, in percent. */
    private static final int[] MINIMUMS = {0, 15, 30};

    public static final int DEFAULT_LIMIT = 50, MAX_LIMIT = 100_000;

    /** The next (or, with {@code back}, previous) value of {@link #MINIMUMS}, wrapping; an unknown value counts as the nearest lower one. */
    public static int cycle(int current, boolean back) {
        int at = 0;
        for (int i = 0; i < MINIMUMS.length; i++) if (MINIMUMS[i] <= current) at = i;
        return MINIMUMS[(at + (back ? MINIMUMS.length - 1 : 1)) % MINIMUMS.length];
    }

    /** The limit one click on from {@code cur} (0 = no limit), clamped to [0, MAX_LIMIT]. */
    public static int stepLimit(int cur, boolean up, boolean shift) {
        int step = shift ? 100 : 10;
        return Math.max(0, Math.min(MAX_LIMIT, cur + (up ? step : -step)));
    }

    /** Minimum roll percent for an orb type (what the Enchanter sold you). */
    public static int minimumPct(OrbType t) {
        int v = GameState.orbing().getInt(key(t), 0);
        return v < 0 ? 0 : Math.min(99, v);
    }

    /** Sets the minimum of an orb type (what the Enchanter sold you, or the Settings row's choice), in percent. */
    public static void setMinimumPct(OrbType t, int pct) {
        GameState.orbing().setInt(key(t), pct);
    }

    /** The minimum shown on a Settings row, by the row's key ({@code reforgeMin} / {@code divinityMin}). */
    public static int minimumPctOf(String rowKey) {
        return minimumPct(typeOf(rowKey));
    }

    /** The Settings row's click: the next (or previous) level of the Enchanter's minimum. */
    public static void cycleMinimum(String rowKey, boolean back) {
        OrbType t = typeOf(rowKey);
        setMinimumPct(t, cycle(minimumPct(t), back));
    }

    private static OrbType typeOf(String rowKey) {
        return rowKey.equals(key(OrbType.REFORGE)) ? OrbType.REFORGE : OrbType.DIVINITY;
    }

    public static double minimum(OrbType t) {
        return minimumPct(t) / 100.0;
    }

    public static String key(OrbType t) {
        return t == OrbType.REFORGE ? "reforgeMin" : "divinityMin";
    }

    /** The panel's limit one click on: like {@link #stepLimit} but never below one step (no limit is the "No cap" toggle). */
    public static int stepPanelLimit(int cur, boolean up, boolean shift) {
        return Math.max(shift ? 100 : 10, stepLimit(cur, up, shift));
    }

    /** The orbing parts a Settings switch can hide: the config keys in section {@code orbing}. */
    public static final String PART_REFORGE = "partReforge",
            PART_DIVINITY = "partDivinity",
            PART_PLANNER = "partPlanner",
            PART_IMPRINT = "partImprint";

    /** Config key (section {@code orbing}): the planner prices orbs and ore from the shop history when the player gave no price. */
    public static final String PRICE_FROM_SHOPS = "priceFromShops";

    /** Whether the shop history is the planner's default price (on by default). */
    public static boolean priceFromShops() {
        return CompanionConfig.getBool("orbing", PRICE_FROM_SHOPS, true);
    }

    /** Whether a part ({@code PART_*} key) is switched on; all are on by default. */
    public static boolean partOn(String key) {
        return CompanionConfig.getBool("orbing", key, true);
    }

    /** The part of an orb type's tab. */
    public static String partOf(OrbType t) {
        return t == OrbType.REFORGE ? PART_REFORGE : PART_DIVINITY;
    }

    /** Whether any of the three item parts (Reforge, Divinity, Planner) is on: else the orbing side panel has nothing to show. */
    public static boolean anyItemPart() {
        return partOn(PART_REFORGE) || partOn(PART_DIVINITY) || partOn(PART_PLANNER);
    }

    /** Whether the panel's "No cap" toggle is on: the run has no orb limit. */
    public static boolean noCap() {
        return CompanionConfig.getInt("orbing", "noCap", 0) == 1;
    }

    public static void toggleNoCap() {
        CompanionConfig.setInt("orbing", "noCap", noCap() ? 0 : 1);
    }

    /** Whether the Divinity tab's "Use affixes" is on: affix-convertible lines leave the Divinity targets and the run finishes them with affixes. */
    public static boolean divinityAffixes() {
        return CompanionConfig.getBool("orbing", "divinityAffixes", false);
    }

    public static void toggleDivinityAffixes() {
        CompanionConfig.setBool("orbing", "divinityAffixes", !divinityAffixes());
    }

    /** Whether the Divinity tab's "Imprint" is on: the run stops to imprint the hardest target line once it rolls at its target. */
    public static boolean divinityImprint() {
        return CompanionConfig.getBool("orbing", "divinityImprint", false);
    }

    public static void toggleDivinityImprint() {
        CompanionConfig.setBool("orbing", "divinityImprint", !divinityImprint());
    }

    public static int defaultLimit() {
        return Math.max(0, CompanionConfig.getInt("orbing", "defaultLimit", DEFAULT_LIMIT));
    }

    public static boolean collapsed() {
        return CompanionConfig.getBool("orbing", "collapsed", false);
    }

    public static void setCollapsed(boolean v) {
        CompanionConfig.setBool("orbing", "collapsed", v);
    }

    private OrbSettings() {}
}
