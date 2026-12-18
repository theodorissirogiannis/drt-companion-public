package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.Aliases;
import com.drtheory.companion.core.domain.DungeonTiers;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Which map world the player is in. One place to change when worlds are told apart differently (plan Q1: Avalon City is
 * in the same {@code minecraft:overworld} as Andalucia, so DR's region tab decides): area "Avalon" = {@value #AVALON},
 * any other area in the overworld = {@value #ANDALUCIA}. A conquest instance ({@code minecraft:conquest_<epoch>_<n>}) is mapped the same way as {@code conquest-<slug>}, tiles only. A dungeon instance ({@code minecraft:dungeon_<epoch>_<n>}, new every run) is mapped
 * per dungeon: {@code dungeon-<slug>} (see {@link #dungeonKey}), once its name is known, so every run of one dungeon merges into one map
 * and nothing is ever written into the overworld's files. A guild village ({@code minecraft:village_<uuid>}) is mapped per guild as {@code village-<slug>}
 * (see {@link #villageKey}), once the region tab ("Guild Village \u203a <guild>") has named the guild; its buildings are learned from the NPCs seen there.
 * Any other dimension (rifts ...) = no mapping (null).
 * While the tab is missing (not drawn for a moment, HUD off) the last known world is kept; before any tab was seen
 * there is no world, so nothing is scanned into the wrong one (e.g. right after the teleport to Avalon).
 */
public final class MapWorld {

    private static final Pattern TRAILING_DASHES = Pattern.compile("-+$");

    private static final Pattern EDGE_DASHES = Pattern.compile("^-+|-+$");

    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

    public static final String ANDALUCIA = "andalucia", AVALON = "avalon-city", WEFERI = "weferi-island";
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String DUNGEON_PREFIX = "dungeon-", CONQUEST_PREFIX = "conquest-", VILLAGE_PREFIX = "village-";
    private static final String VILLAGE_DIM = "minecraft:village_";
    private static final String CONQUEST_DIM = "minecraft:conquest_";
    private static final String DUNGEON_DIM = "minecraft:dungeon_";
    private static final String RIFT_DIM = "minecraft:rift_";
    private static final int MAX_SLUG = 30; // the pack's entry pattern allows 80 characters per world (prefix included)

    /** Chat may name the dungeon this long before the client sees the new dimension. */
    private static final long CHAT_LEAD_MS = 5000L;

    private static volatile String chatDungeon;
    private static volatile long chatDungeonAt;

    /** The dungeon name chat gave ("[Dungeon] You have entered Bandit Trove."); called by the dungeon tracker. */
    public static void setChatDungeon(String name) {
        chatDungeon = name == null || name.isBlank() ? null : name.trim();
        chatDungeonAt = System.currentTimeMillis();
    }

    /** The chat name when it was given for the dimension entered at {@code dimSinceMs} (not an earlier run's name), else null. */
    public static String chatDungeon(long dimSinceMs) {
        return chatDungeon != null && chatDungeonAt >= dimSinceMs - CHAT_LEAD_MS ? chatDungeon : null;
    }

    /**
     * Region tab areas that name an instance, not a place of the overworld ("Dungeon" shows for a tick or two after leaving a dungeon, "Guild Village"
     * inside a village): never an Andalucia area. Lower case.
     */
    private static final Set<String> INSTANCE_AREAS = Set.of("dungeon", "guild village");

    public static boolean isInstanceArea(String area) {
        return area != null && INSTANCE_AREAS.contains(area.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isDungeonDimension(String dimension) {
        return dimension != null && dimension.startsWith(DUNGEON_DIM);
    }

    /** A rift instance ({@code minecraft:rift_<n>}); like a dungeon it has no map of its own. */
    public static boolean isRiftDimension(String dimension) {
        return dimension != null && dimension.startsWith(RIFT_DIM);
    }

    public static boolean isDungeon(String world) {
        return world != null && world.startsWith(DUNGEON_PREFIX);
    }

    /** A conquest instance ({@code minecraft:conquest_<epoch>_<n>}, new every conquest). */
    public static boolean isConquestDimension(String dimension) {
        return dimension != null && dimension.startsWith(CONQUEST_DIM);
    }

    public static boolean isConquest(String world) {
        return world != null && world.startsWith(CONQUEST_PREFIX);
    }

    /** A guild village ({@code minecraft:village_<uuid>}, one dimension per guild). */
    public static boolean isVillageDimension(String dimension) {
        return dimension != null && dimension.startsWith(VILLAGE_DIM);
    }

    public static boolean isVillage(String world) {
        return world != null && world.startsWith(VILLAGE_PREFIX);
    }

    /** A dungeon, conquest or guild village map: tiles (plus spawns / points of interest for dungeons, the buildings of a village), one per instance name. */
    public static boolean isInstance(String world) {
        return isDungeon(world) || isConquest(world) || isVillage(world);
    }

    /** Whether a world goes into a map pack: every world except a guild village (a village is the player's own, its layout differs per guild). */
    public static boolean isExportable(String world) {
        return !isVillage(world);
    }

    /** {@code village-<slug>} for a guild's name as the region tab gives it, or null when the name is empty. */
    public static String villageKey(String guild) {
        String s = slug(guild);
        return s == null ? null : VILLAGE_PREFIX + s;
    }

    /** Whether the region tab's area is the guild village's ("Guild Village" before the arrow, the guild after it). */
    public static boolean isVillageArea(String area) {
        return area != null && "guild village".equals(area.trim().toLowerCase(Locale.ROOT));
    }

    /** {@code conquest-<slug>} for a conquest name ("Frostspire Peak"), or null when the name is empty. */
    public static String conquestKey(String name) {
        String s = slug(name);
        return s == null ? null : CONQUEST_PREFIX + s;
    }

    /**
     * Whether the world is an enclosed interior (Avalon City's cavern, a dungeon): no surface to speak of, so the map follows the
     * height bands / caves layers there and shows its items on every layer.
     */
    public static boolean isInterior(String world) {
        return AVALON.equals(world) || isDungeon(world);
    }

    /**
     * Stable file-name form of a dungeon name, the same for the region tab ("The Bandit Trove") and chat ("Bandit Trove"): lower case,
     * a leading "The" dropped, apostrophes removed, anything else that is not a letter or digit becomes one "-". Null when nothing is left.
     */
    public static String slug(String name) {
        if (name == null) return null;
        String s = name.trim().toLowerCase(Locale.ROOT).replace("'", "").replace("\u2019", "");
        if (s.startsWith("the ")) s = s.substring(4);
        else if (s.equals("the")) return null;
        s = EDGE_DASHES.matcher(NON_SLUG.matcher(s).replaceAll("-")).replaceAll("");
        if (s.length() > MAX_SLUG)
            s = TRAILING_DASHES.matcher(s.substring(0, MAX_SLUG)).replaceAll("");
        return s.isEmpty() ? null : s;
    }

    /** {@code dungeon-<slug>} for a dungeon name, or null when the name is empty. */
    public static String dungeonKey(String name) {
        String s = slug(name);
        return s == null ? null : DUNGEON_PREFIX + s;
    }

    /** Readable name of a world for menus: "Andalucia", "Avalon City", "Bandit Trove" (the dungeon's slug in words, or the saved name). */
    public static String label(String world) {
        if (ANDALUCIA.equals(world)) return "Andalucia";
        if (AVALON.equals(world)) return "Avalon City";
        if (WEFERI.equals(world)) return "Weferi Island";
        if (!isInstance(world)) return world;
        StringBuilder b = new StringBuilder();
        int prefix = isDungeon(world)
                ? DUNGEON_PREFIX.length()
                : isVillage(world) ? VILLAGE_PREFIX.length() : CONQUEST_PREFIX.length();
        for (String w : world.substring(prefix).split("-")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    /**
     * Avalon City's box in the overworld's coordinates (the cavern's tiles span x -2560..-1024, z -4096..-2048; its chests x -1978..-928,
     * z -3697..-3002; Andalucia lies at z -1024 and up, nothing at all between). The region tab, which tells the two worlds apart, lags a
     * teleport by a few seconds while a block scan already reads the new chunks, so a position decides too ({@link #contains}).
     */
    public static final int AVALON_MIN_X = -2600, AVALON_MAX_X = -800, AVALON_MIN_Z = -4100, AVALON_MAX_Z = -2200;

    public static boolean inAvalonBox(double x, double z) {
        return x >= AVALON_MIN_X && x <= AVALON_MAX_X && z >= AVALON_MIN_Z && z <= AVALON_MAX_Z;
    }

    /**
     * Weferi Island's box (the starter island, seen around x 3011, z 3008; nothing else lies there). Generous on purpose: the owner confirms it
     * by walking the island. Andalucia's tiles end at x 2048 / z 2560, Avalon lies at negative z, so the three boxes never overlap.
     */
    public static final int WEFERI_MIN_X = 2600, WEFERI_MAX_X = 3700, WEFERI_MIN_Z = 2600, WEFERI_MAX_Z = 3700;

    public static boolean inWeferiBox(double x, double z) {
        return x >= WEFERI_MIN_X && x <= WEFERI_MAX_X && z >= WEFERI_MIN_Z && z <= WEFERI_MAX_Z;
    }

    /**
     * Whether a block position can belong to the world: Andalucia is the overworld outside Avalon's and Weferi's boxes, Avalon City and
     * Weferi Island are inside theirs; any other world has no known bounds (true). Used to keep a scan's finds out of the wrong world's files
     * while the tab catches up.
     */
    public static boolean contains(String world, double x, double z) {
        if (ANDALUCIA.equals(world)) return !inAvalonBox(x, z) && !inWeferiBox(x, z);
        if (AVALON.equals(world)) return inAvalonBox(x, z);
        if (WEFERI.equals(world)) return inWeferiBox(x, z);
        return true;
    }

    /** Whether the world's observation observers (mobs, chests, NPCs, spawns, regions ...) run: the overworld's three worlds only. */
    public static boolean observed(String world) {
        return ANDALUCIA.equals(world) || AVALON.equals(world) || WEFERI.equals(world);
    }

    /** Whether the ore and pond observers run: Andalucia and Avalon City (Weferi Island keeps chests, NPCs and spawns only). */
    public static boolean observesNature(String world) {
        return ANDALUCIA.equals(world) || AVALON.equals(world);
    }

    /** Whether the spawn observer (mob spawn areas, elites, named elites) runs in the world: the overworld's two worlds and every dungeon map. */
    public static boolean spawnObserved(String world) {
        return observed(world) || isDungeon(world);
    }

    /**
     * @param dimension dimension id ("minecraft:overworld") or null when not in a level
     * @param area      area of DR's region tab ("Avalon", "Cyrene", "Dungeon" ...) when the tab is showing now, else null
     * @param region    region of the tab ("Cyrene Plains"; inside a dungeon "The Bandit Trove") or null
     * @param chatName  the dungeon name from chat, or null
     * @param last      the world returned last time (null = none yet)
     * @return the world id, or null for "no map here"
     */
    public static String resolve(String dimension, String area, String region, String chatName, String last) {
        return resolve(dimension, area, region, chatName, null, last);
    }

    /** As above; {@code conquestName} (the conquest tracker's) names the map inside a {@code minecraft:conquest_*} dimension. */
    public static String resolve(
            String dimension, String area, String region, String chatName, String conquestName, String last) {
        return resolve(dimension, area, region, chatName, conquestName, last, Double.NaN, Double.NaN);
    }

    /**
     * As above with the player's position: while the overworld's tab is not known, the player standing inside Weferi Island's box is on Weferi
     * Island (the box decides, like {@link #contains}); NaN = position unknown.
     */
    public static String resolve(
            String dimension,
            String area,
            String region,
            String chatName,
            String conquestName,
            String last,
            double x,
            double z) {
        if (isConquestDimension(dimension)) {
            String key = conquestKey(conquestName);
            return key != null ? key : isConquest(last) ? last : null; // no name yet: nothing is written until it is
        }
        if (isDungeonDimension(dimension)) {
            boolean tab =
                    area != null && "dungeon".equalsIgnoreCase(area.trim()) && region != null && !region.isBlank();
            String tabKey = tab ? dungeonKey(DungeonTiers.canonical(region)) : null;
            if (tabKey != null) return tabKey; // the tab is authoritative: only it may change the key
            if (isDungeon(last))
                return last; // inside one dungeon dimension the key stays (chat spells some names differently)
            return dungeonKey(DungeonTiers.canonical(
                    chatName)); // null while the name is not known: nothing is written until it is
        }
        if (isVillageDimension(dimension)) {
            String key = isVillageArea(area) ? villageKey(region) : null;
            return key != null
                    ? key
                    : isVillage(last) ? last : null; // the tab names the guild; nothing is written before it does
        }
        if (!OVERWORLD.equals(dimension)) return null;
        if (area == null
                || area.isBlank()
                || isInstanceArea(
                        area)) { // not known (yet): the box decides on Weferi Island, else keep the last overworld
            // world
            if (inWeferiBox(x, z)) return WEFERI;
            return isInstance(last) ? null : last;
        }
        if (Aliases.isWeferiIsland(area) || Aliases.isWeferiIsland(region))
            return WEFERI; // "Weferi Island" alone, "Weferi Island › X", or as the region of another area
        return "avalon".equalsIgnoreCase(area.trim()) ? AVALON : ANDALUCIA;
    }

    /** How long after a level change the player's position may stand in for a region tab that has not arrived. */
    public static final long FALLBACK_AFTER_MS = 4000L;

    /**
     * The world to <em>draw</em> when DR's region tab has not named one: in the overworld, once {@link #FALLBACK_AFTER_MS} have passed since
     * the level changed, the player's position decides (Avalon's and Weferi's boxes, anywhere else Andalucia). Null otherwise, and always null
     * while a world is known. It is never a reason to scan, sample or file anything: those wait for the tab.
     */
    public static String drawFallback(String world, String dimension, long sinceLevelChangeMs, double x, double z) {
        if (world != null || !OVERWORLD.equals(dimension) || sinceLevelChangeMs < FALLBACK_AFTER_MS) return null;
        if (Double.isNaN(x) || Double.isNaN(z)) return null;
        return inAvalonBox(x, z) ? AVALON : inWeferiBox(x, z) ? WEFERI : ANDALUCIA;
    }

    /** Overworld / non-dungeon form (no dungeon name known). */
    public static String resolve(String dimension, String area, String last) {
        return resolve(dimension, area, null, null, last);
    }

    private MapWorld() {}
}
