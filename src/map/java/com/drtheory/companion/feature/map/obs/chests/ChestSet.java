package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.SpatialIndex;
import com.drtheory.companion.feature.map.obs.MiscChests;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;

/**
 * The loot chests of one map world and the rules that build them. Pure (no Minecraft types).
 * <ul>
 * <li>Chests are deduplicated by block position: seeing one again only refreshes {@code lastSeen} (at most every
 *     {@value #REFRESH_MS} ms, so a particle stream does not rewrite the file) and fills in a type or tier that was missing.</li>
 * <li>An opening ({@link #opened}) counts {@code timesOpened} and sets {@code lastOpened}; a chest never seen before is
 *     recorded by it. A second opening of the same position within {@value #OPEN_DEDUPE_MS} ms is the same opening
 *     reported by another source (chat and block state) and is not counted again.</li>
 * <li>A chest typed {@code food} / {@code normal} / {@code elite} is never overwritten by another type (the first one wins),
 *     but an unknown one takes the first real type.</li>
 * </ul>
 */
public final class ChestSet {

    public static final long REFRESH_MS = 30_000L;
    /** One opening reported twice within this long (the unlock message and the vault's block state change) counts once. */
    public static final long OPEN_DEDUPE_MS = 5_000L;

    public static final String UNKNOWN = "unknown";
    /** The Miscellaneous type: a one-off reward chest (a Writable Book), never tiered (tier 0), see {@link MiscChests}. */
    public static final String MISC = "misc";
    /** A chest nobody typed with the player this close (blocks) for this long (ms, in total) is a plain trial spawner. */
    public static final double PLAIN_RANGE = 16.0;

    public static final long PLAIN_MS = 5_000L;
    /** The one block state a DR loot chest rests in; any other state is a live vanilla spawner or vault. */
    public static final String RESTING_STATE = "inactive";

    public final String world;
    private final Map<Long, Chest> byPos = new HashMap<>();
    /** Changed since the last save. */
    public boolean dirty;
    /** How many records the last {@link ChestStore#fromJson} dropped for lying outside the world ({@link com.drtheory.companion.core.domain.world.MapWorld#contains}). */
    public int rejected;
    /** Bumped on every change (unlike {@code dirty}, a save never resets it): the map's spatial index rebuilds when it moves. */
    private long version;

    public long version() {
        return version;
    }

    private void touch() {
        dirty = true;
        version++;
    }

    /** Only saved data changed (lastSeen): the map draws the same, so the version stays. */
    private void markDirty() {
        dirty = true;
    }

    public ChestSet(String world) {
        this.world = world;
    }

    /** The list {@link #reclassifyMisc} matches against; the bundled one unless a test sets another. */
    MiscChests misc = MiscChests.bundled();

    /** Makes the chest Miscellaneous (no tier, never plain) when it is a listed spot; returns whether it changed. */
    private boolean applyMisc(Chest c) {
        if (!misc.contains(world, c.x, c.y, c.z)) return false;
        boolean changed = !MISC.equals(c.type) || c.tier != 0 || c.plain;
        c.type = MISC;
        c.tier = 0;
        c.plain = false;
        return changed;
    }

    /**
     * A chest at a listed Miscellaneous spot is Miscellaneous whatever type it was recorded with ({@link MiscChests}); returns how
     * many changed. Called after a file or a pack is read, and by {@link #seen} for every sighting.
     */
    public int reclassifyMisc() {
        int n = 0;
        for (Chest c : byPos.values()) if (applyMisc(c)) n++;
        if (n > 0) touch();
        return n;
    }

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    public Chest at(int x, int y, int z) {
        return byPos.get(key(x, y, z));
    }

    /** Registers a chest loaded from disk. */
    public void put(Chest c) {
        byPos.put(key(c.x, c.y, c.z), c);
        version++;
    }

    public int size() {
        return byPos.size();
    }

    /** The chests, oldest first (a cached read-only list, rebuilt only when a chest was added: the map asks every frame). */
    public List<Chest> chests() {
        List<Chest> l = sorted;
        if (l == null
                || l.size() != byPos.size()) { // chests are only ever added, so the size tells when the cache is stale
            l = new ArrayList<>(byPos.values());
            l.sort((a, b) -> Long.compare(a.firstSeen, b.firstSeen));
            sorted = Collections.unmodifiableList(l);
            l = sorted;
        }
        return l;
    }

    private List<Chest> sorted;

    /**
     * A typed particle was seen over a chest block ({@link ChestFinder}): records the chest at the block with its block id and
     * type. Returns it.
     */
    public Chest discovered(int x, int y, int z, String block, String type, int tier, long now) {
        Chest c = seen(x, y, z, type, tier, now);
        if (block != null && !block.equals(c.block)) {
            c.block = block;
            touch();
        }
        return c;
    }

    /**
     * Takes in a lower layer (a map pack's chests): a chest this set has stays as it is (gaps in its type, tier, block and state
     * are filled from the pack's), a chest only the pack has is added. In-game observation wins.
     */
    public void mergeUnder(ChestSet pack) {
        for (Chest p : pack.chests()) {
            Chest c = at(p.x, p.y, p.z);
            if (c == null) {
                put(p);
                touch();
                continue;
            }
            if (UNKNOWN.equals(c.type) && !UNKNOWN.equals(p.type)) {
                c.type = p.type;
                touch();
            }
            if (c.tier == 0 && p.tier > 0 && !MISC.equals(c.type)) {
                c.tier = p.tier;
                touch();
            }
            if (c.wikiTier == 0 && p.wikiTier > 0) c.wikiTier = p.wikiTier;
            if (c.block == null && p.block != null) {
                c.block = p.block;
                touch();
            }
            if (c.state == null && p.state != null) {
                c.state = p.state;
                c.ominous = p.ominous;
                touch();
            }
            if (UNKNOWN.equals(c.type) && !c.plain && p.plain) {
                c.plain = true;
                touch();
            }
        }
        reclassifyMisc();
    }

    /**
     * Derives every chest's tier from the spawn areas around it ({@link ChestTiers}); returns how many changed. A change bumps the
     * version, so the map's index and group caches rebuild; chests whose tier stays the same cost nothing but the lookup.
     */
    public int retier(SpatialIndex<SpawnArea> areas) {
        int changed = 0;
        for (Chest c : byPos.values()) {
            if (MISC.equals(c.type)) continue; // Miscellaneous has no tier
            int t = ChestTiers.derive(c.x + 0.5, c.y + 0.5, c.z + 0.5, areas, c.wikiTier);
            if (t != c.tier) {
                c.tier = t;
                changed++;
            }
        }
        if (changed > 0) touch();
        return changed;
    }

    /** Whether a state means the block is a live vanilla spawner / vault ({@code waiting_for_players}, {@code active} ...), not a resting DR chest. */
    public static boolean livingState(String state) {
        return state != null && !RESTING_STATE.equals(state);
    }

    /** Marks an untyped chest plain when it meets the state rule (also used when loading old files). Returns whether it changed. */
    public static boolean settleByState(Chest c) {
        if (c.plain || !UNKNOWN.equals(c.type) || !livingState(c.state)) return false;
        c.plain = true;
        return true;
    }

    /**
     * The player is at ({@code px}, {@code py}, {@code pz}) and {@code dtMs} ms went by: every untyped, not yet plain chest within
     * {@value #PLAIN_RANGE} blocks (3D) whose chunk is loaded adds the time, and one that reaches {@value #PLAIN_MS} ms becomes plain.
     * Returns how many became plain.
     */
    public int accrueNear(double px, double py, double pz, long dtMs, BiPredicate<Integer, Integer> chunkLoaded) {
        if (dtMs <= 0) return 0;
        int settled = 0;
        double r2 = PLAIN_RANGE * PLAIN_RANGE;
        for (Chest c : byPos.values()) {
            if (c.plain || !UNKNOWN.equals(c.type)) continue;
            double dx = c.x + 0.5 - px, dy = c.y + 0.5 - py, dz = c.z + 0.5 - pz;
            if (dx * dx + dy * dy + dz * dz > r2 || !chunkLoaded.test(c.x >> 4, c.z >> 4)) continue;
            c.nearMs += dtMs;
            if (c.nearMs >= PLAIN_MS) {
                c.plain = true;
                settled++;
                touch();
            } else markDirty();
        }
        return settled;
    }

    /** The chest nearest to the point within {@code radius} blocks (3D), or null. */
    public Chest nearest(double x, double y, double z, double radius) {
        Chest best = null;
        double bd = radius * radius;
        for (Chest c : byPos.values()) {
            double dx = c.x + 0.5 - x, dy = c.y + 0.5 - y, dz = c.z + 0.5 - z, d = dx * dx + dy * dy + dz * dz;
            if (d <= bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    /** A chest is in view (or its type was just read): adds or refreshes it; returns it. */
    public Chest seen(int x, int y, int z, String type, int tier, long now) {
        Chest c = byPos.get(key(x, y, z));
        if (c == null) {
            c = new Chest(x, y, z, norm(type), Math.max(0, tier), now);
            c.wikiTier = c.tier;
            if (MISC.equals(c.type)) c.tier = 0;
            applyMisc(c);
            byPos.put(key(x, y, z), c);
            touch();
            Perf.count(MapPerfKeys.CHEST_FOUND);
            if (!UNKNOWN.equals(c.type)) Perf.count(MapPerfKeys.CHEST_TYPED);
            return c;
        }
        if (!UNKNOWN.equals(norm(type))
                && c.plain) { // a plain spawner that shows a typed particle is a chest after all
            c.plain = false;
            touch();
        }
        if (UNKNOWN.equals(c.type) && !UNKNOWN.equals(norm(type))) {
            c.type = norm(type);
            if (MISC.equals(c.type)) c.tier = 0;
            touch();
            Perf.count(MapPerfKeys.CHEST_TYPED);
        }
        if (applyMisc(c)) touch(); // a listed spot is Miscellaneous whatever particle typed it
        if (c.wikiTier == 0 && tier > 0) c.wikiTier = tier;
        if (c.tier == 0
                && tier > 0
                && !MISC.equals(c.type)) { // provisional until the spawn areas around it are known (retier)
            c.tier = tier;
            touch();
        }
        if (now - c.lastSeen >= REFRESH_MS) {
            c.lastSeen = now;
            markDirty();
        }
        return c;
    }

    /** The vault block's state was read: records it (and whether it is ominous). */
    public Chest state(int x, int y, int z, String state, boolean ominous, long now) {
        Chest c = seen(x, y, z, null, 0, now);
        if (!Objects.equals(c.state, state) || c.ominous != ominous) {
            c.state = state;
            c.ominous = ominous;
            touch();
        }
        if (settleByState(c)) touch();
        return c;
    }

    /** The chest was opened at {@code now}; a repeat within {@value #OPEN_DEDUPE_MS} ms of the last opening is not counted. */
    public Chest opened(int x, int y, int z, String type, int tier, long now) {
        Chest c = seen(x, y, z, type, tier, now);
        if (c.lastOpened > 0 && now - c.lastOpened < OPEN_DEDUPE_MS) return c;
        c.timesOpened++;
        c.lastOpened = now;
        c.lastSeen = Math.max(c.lastSeen, now);
        touch();
        return c;
    }

    private static String norm(String type) {
        return type == null || type.isBlank() ? UNKNOWN : type;
    }
}
