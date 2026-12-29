package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Which markers the map shows. Held statically because the map screen is rebuilt each time it opens; the config
 * ({@code map.markers.<key>}) loads and saves it. Everything is on by default.
 * <p>
 * Two levels: a <b>group switch</b> per {@link MarkerGroup} ({@code map.markers.<group id>}) and <b>leaf switches</b> under it,
 * each named by a key with a dot ({@code elites.t3}, {@code chests.food.t2}, {@code chests.pending}, {@code ore.coal_ore},
 * {@code dungeons.bandit_trove}). A leaf shows when its group is on and the leaf is on. The Markers menu ({@link MarkerMenu})
 * drives both; an old config that only has the group switch keeps working (a group that was off stays off). Every change bumps
 * {@link #version()} so an overlay's cache can tell the filter moved. Pure (no Minecraft types).
 */
public final class MarkerFilter {

    private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");

    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

    private static final Set<MarkerGroup> OFF_GROUPS = EnumSet.noneOf(MarkerGroup.class);
    /** Leaf keys that are switched off. */
    private static final Set<String> OFF_LEAVES = new HashSet<>();

    private static int version;
    /** True while the minimap draws its own families: every switch reads as on (see {@link #withoutFilters}). */
    private static volatile boolean bypass;

    /** The kinds that have tier switches T1-T5 ({@code <id>.t<n>}). */
    private static final Set<MarkerGroup> TIERED = EnumSet.of(
            MarkerGroup.MOBS,
            MarkerGroup.ELITES,
            MarkerGroup.NAMED_ELITES,
            MarkerGroup.OUTPOSTS,
            MarkerGroup.RIFTS,
            MarkerGroup.ALTARS,
            MarkerGroup.PONDS);

    public static final List<String> CHEST_TYPES = List.of("food", "normal", "elite");
    public static final String CHESTS_PENDING = "chests.pending";
    /** The Miscellaneous chests' one switch ({@code map.markers.chests.misc}): they have no tier, so they sit outside the tier grid. */
    public static final String CHESTS_MISC = "chests.misc";

    public static synchronized boolean groupOn(MarkerGroup g) {
        return bypass || !OFF_GROUPS.contains(g);
    }

    /** Whether the group is on and this world's map has it at all ({@link com.drtheory.companion.feature.map.WorldOptions}); what the overlays ask. */
    public static boolean groupOn(String world, MarkerGroup g) {
        return WorldOptions.allows(world, g) && groupOn(g);
    }

    public static synchronized void setGroup(MarkerGroup g, boolean on) {
        if (on ? OFF_GROUPS.remove(g) : OFF_GROUPS.add(g)) version++;
    }

    /** Bumps {@link #version()}: another filter ({@link ChestKeyFilter}, {@link LevelFilter}) moved. */
    static synchronized void touch() {
        version++;
    }

    /** Bumped by every change: a cache keyed on it is rebuilt when any switch moved. */
    public static synchronized int version() {
        return bypass
                ? ~version
                : version; // a cache filled with the filter's answers is not reused for the unfiltered ones
    }

    /**
     * Runs {@code draw} with every group and leaf switch reading as on: the minimap's six switches alone decide what it shows, not the
     * fullscreen map's MARKERS menu. Draw thread only; nests safely.
     */
    public static void withoutFilters(Runnable draw) {
        boolean before = bypass;
        bypass = true;
        try {
            draw.run();
        } finally {
            bypass = before;
        }
    }

    /** Whether {@link #withoutFilters} is running. */
    public static boolean bypassed() {
        return bypass;
    }

    // ------------------------------------------------------------------ leaves

    public static synchronized boolean leafOn(String key) {
        return bypass || !OFF_LEAVES.contains(key);
    }

    public static synchronized void setLeaf(String key, boolean on) {
        if (on ? OFF_LEAVES.remove(key) : OFF_LEAVES.add(key)) version++;
    }

    /** Whether a leaf is shown: its group is on as well. */
    public static synchronized boolean shown(MarkerGroup g, String key) {
        return groupOn(g) && leafOn(key);
    }

    // ------------------------------------------------------------------ tiers

    /** Whether a kind has its own tier switches. */
    public static boolean hasKindTiers(MarkerGroup kind) {
        return TIERED.contains(kind);
    }

    public static String tierKey(MarkerGroup kind, int tier) {
        return kind.id + ".t" + tier;
    }

    /**
     * The kind's own tier switch; on by default. A kind with no tier switches is always on. Something with no tier (0, or outside
     * 1..5: the website's untiered rifts) shows while any of the kind's tier switches is on, so switching every tier off hides it too.
     */
    public static synchronized boolean kindTierOn(MarkerGroup kind, int tier) {
        if (!hasKindTiers(kind)) return true;
        if (tier >= 1 && tier <= 5) return leafOn(tierKey(kind, tier));
        for (int t = 1; t <= 5; t++) if (leafOn(tierKey(kind, t))) return true;
        return false;
    }

    public static synchronized void setKindTier(MarkerGroup kind, int tier, boolean on) {
        if (hasKindTiers(kind) && tier >= 1 && tier <= 5) setLeaf(tierKey(kind, tier), on);
    }

    /** Whether something of that tiered kind and tier shows: the kind's switch and its tier switch say yes. */
    public static synchronized boolean tierShown(MarkerGroup kind, int tier) {
        return groupOn(kind) && kindTierOn(kind, tier);
    }

    /** Elites and named elites; as {@link #tierShown}. */
    public static boolean eliteOn(MarkerGroup kind, int tier) {
        return tierShown(kind, tier);
    }

    /** A plain mob (spawn area or live mob) of that tier. */
    public static boolean mobOn(int tier) {
        return tierShown(MarkerGroup.MOBS, tier);
    }

    /** A fish pond of that fish tier. */
    public static boolean pondOn(int tier) {
        return tierShown(MarkerGroup.PONDS, tier);
    }

    // ------------------------------------------------------------------ chests

    public static String chestKey(String type, int tier) {
        return "chests." + type + ".t" + tier;
    }

    /**
     * Whether a typed chest shows: the Chests group is on and the switch of its type and tier is. A chest whose tier is not known
     * (0) shows when any tier of its type is on; a type with no switches (not food / normal / elite) follows the group.
     */
    public static synchronized boolean chestOn(String type, int tier) {
        if (!groupOn(MarkerGroup.CHESTS)) return false;
        if (ChestLayer.MISC.equals(type)) return leafOn(CHESTS_MISC);
        boolean known = false;
        for (String t : CHEST_TYPES) known |= t.equals(type);
        if (!known) return true;
        if (tier >= 1 && tier <= 5) return leafOn(chestKey(type, tier));
        for (int t = 1; t <= 5; t++) if (leafOn(chestKey(type, t))) return true;
        return false;
    }

    /** The "Pending chests" row: the "?" chests (type not seen yet). */
    public static synchronized boolean pendingChestsOn() {
        return shown(MarkerGroup.CHESTS, CHESTS_PENDING);
    }

    // ------------------------------------------------------------------ dungeons, ores

    /** "Bandit Trove" to "bandit_trove": the key part of a dungeon's own switch. */
    public static String slug(String name) {
        String s = name == null
                ? ""
                : EDGE_UNDERSCORES
                        .matcher(NON_SLUG.matcher(name.toLowerCase(Locale.ROOT)).replaceAll("_"))
                        .replaceAll("");
        return s.isEmpty() ? "unnamed" : s;
    }

    public static String dungeonKey(String name) {
        return "dungeons." + slug(name);
    }

    public static synchronized boolean oreOn(String type) {
        return leafOn("ore." + type);
    }

    public static synchronized void setOre(String type, boolean on) {
        setLeaf("ore." + type, on);
    }

    /** Whether veins of that ore type show: the Ores group and the type's own switch are on. */
    public static synchronized boolean acceptsOre(String type) {
        return groupOn(MarkerGroup.ORES) && oreOn(type);
    }

    // ------------------------------------------------------------------ markers

    /** Whether the filter lets the marker through (group, tier switch, a dungeon's own switch). */
    public static synchronized boolean accepts(Marker m) {
        MarkerGroup g = m.group();
        if (!groupOn(g) || !kindTierOn(g, m.tier())) return false;
        return g != MarkerGroup.DUNGEONS || leafOn(dungeonKey(m.name()));
    }

    /** Back to the defaults (everything on); for tests. */
    public static synchronized void reset() {
        OFF_GROUPS.clear();
        OFF_LEAVES.clear();
        ChestKeyFilter.reset();
        LevelFilter.reset();
        version++;
    }

    private MarkerFilter() {}
}
