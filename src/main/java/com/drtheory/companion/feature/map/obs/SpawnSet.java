package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.feature.map.MapWorld;
import com.drtheory.companion.feature.map.SpatialIndex;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * The mob spawn areas of one map world and the rules that build them. Pure (no Minecraft types).
 * <ul>
 * <li>Mobs are keyed by UUID. A UUID not seen before ("first sighting") joins the nearest area of the same base name,
 *     tier and elite flag whose box is within {@value #JOIN} blocks (and {@value #VERT} vertically), else starts a new
 *     area; the box grows to hold the first sighting (only first sightings: a mob that chases you far must not stretch
 *     its home).</li>
 * <li>Areas of the same kind whose boxes come within {@value #MERGE} blocks are merged (older id wins).</li>
 * <li>Per sample, the live UUIDs are counted per area through the UUID's area; the area keeps the maximum
 *     ({@code peakAlive}), so re-seeing, re-rendering and relogging never inflate it.</li>
 * <li>A kill (see {@link #kill}) is remembered as pending. The next first sighting in that area is a respawn and
 *     yields a sample (its time since the kill) only if the player stayed within {@value #WATCH} blocks of the area
 *     since the kill (a mob first seen because you walked back is not a respawn) and it is under
 *     {@value #MAX_RESPAWN_MS} ms; unwatched or stale kills are dropped. Each respawn consumes the oldest pending kill.</li>
 * </ul>
 */
public final class SpawnSet {

    public static final double JOIN = 16.0, MERGE = 6.0, VERT = 16.0, WATCH = 40.0;
    public static final long MAX_RESPAWN_MS = 30L * 60_000L;
    private static final int MAX_PENDING = 20;

    /** A first sighting; {@code respawnMs} is the respawn sample it produced, or -1. */
    public record Sighting(int areaId, LiveMob mob, long respawnMs) {}

    public final String world;
    final List<SpawnArea> areas = new ArrayList<>();
    int nextId = 1;
    /** Changed since the last save. */
    boolean dirty;
    /** Bumped on every change (unlike {@code dirty}, a save never resets it): the map's spatial index rebuilds when it moves. */
    private long version;

    public long version() {
        return version;
    }

    /** Something the map draws changed (geometry, kind, head, membership, pending state): saves and rebuilds the map index. */
    private void touch() {
        dirty = true;
        version++;
    }

    /** Only saved data changed (lastSeen, peakAlive ...): the map's draw data is untouched, so the version stays. */
    private void markDirty() {
        dirty = true;
    }

    final Map<String, SpawnArea> byUuid = new HashMap<>();
    /** UUIDs first seen without a level (the plate had not loaded yet, or showed none): their level is counted when it shows up. Not saved. */
    private final LinkedHashSet<String> awaitingLevel = new LinkedHashSet<>();

    private static final int MAX_AWAITING = 4000;

    private void awaitLevel(String uuid) {
        awaitingLevel.add(uuid);
        if (awaitingLevel.size() > MAX_AWAITING) {
            Iterator<String> it = awaitingLevel.iterator();
            it.next();
            it.remove();
        }
    }
    /** The areas by box (64-block cells), kept in step with every box change: joins and merges look only at the neighbours. */
    private final SpatialIndex<SpawnArea> grid = new SpatialIndex<>(6);
    /** Set when areas were registered from outside a sample (a load): the next merge pass covers all of them once. */
    private boolean fullMerge;

    /** Pairs of areas the join / merge checks looked at so far (perf evidence, tests). */
    public long examined() {
        return grid.examined();
    }

    private void file(SpawnArea a) {
        grid.add(a, (int) Math.floor(a.minX), (int) Math.floor(a.minZ), (int) Math.ceil(a.maxX), (int)
                Math.ceil(a.maxZ));
    }

    public SpawnSet(String world) {
        this.world = world;
    }

    /** Takes in a lower layer (a map pack's areas): an area of the same kind within {@value #MERGE} blocks of a live one is skipped, the others are added under new ids. */
    public void mergeUnder(SpawnSet pack) {
        for (SpawnArea p : pack.areas) {
            boolean[] covered = {false};
            grid.query(p.minX - MERGE - 1, p.minZ - MERGE - 1, p.maxX + MERGE + 1, p.maxZ + MERGE + 1, a -> {
                if (a.sameKind(p) && a.gap(p) <= MERGE && a.vGap(p) <= VERT) covered[0] = true;
            });
            if (covered[0]) continue;
            p.id = nextId;
            add(p);
            touch();
        }
    }

    /** Registers an area loaded from disk (its UUIDs become known). */
    void add(SpawnArea a) {
        areas.add(a);
        file(a);
        fullMerge = true;
        for (String u : a.uuids) byUuid.put(u, a);
        nextId = Math.max(nextId, a.id + 1);
    }

    private boolean fixedBoss(LiveMob m) {
        return DungeonBosses.isFixedBoss(world, m.name()) || DungeonBosses.isFixedBoss(world, m.base());
    }

    /** A mob the world's map does not record at all ({@link DungeonMobs}). */
    private boolean ignored(LiveMob m) {
        return DungeonMobs.ignored(world, m.name()) || DungeonMobs.ignored(world, m.base());
    }

    /** A loot slime ("Greedy Loot Slime", base name "Loot Slime"): relic-perk ambushes that follow the player, not a spawn. */
    public static boolean lootSlime(String name) {
        return name != null && (name.equals("Loot Slime") || name.endsWith(" Loot Slime"));
    }

    /**
     * The full names only a rift or an infernal gateway spawns, which the map does not record: the lurkers and demons (endermen), the Rift
     * Minions and Titans, and the gateway's Infernal Imps and Witches (in recorded scans every one of them sits on an event spot, at
     * the event's level).
     */
    public static final java.util.Set<String> EVENT_MOBS = java.util.Set.of(
            "Rift Lurker", "Infernal Demon", "Rift Minion", "Rift Titan", "Infernal Imp", "Infernal Witch");

    /**
     * The full names a gateway also spawns but a region has too (Infernal Daemons are the Daemon regions' mobs, Infernal Skeletons the
     * Demonic ones'): not recorded while an {@link #EVENT_MOBS} mob stands within {@value #PACK_RADIUS} blocks.
     */
    public static final java.util.Set<String> EVENT_PACK = java.util.Set.of("Infernal Daemon", "Infernal Skeleton");

    /** How near (blocks, on the ground plane) an event mob must be for an {@link #EVENT_PACK} mob to count as the event's. */
    public static final double PACK_RADIUS = 40;

    /**
     * A mob a rift or an infernal gateway spawns and the map does not record ({@link #EVENT_MOBS}). Only in the open worlds: the events
     * are there, and an instance (a dungeon whose own mobs are lurkers) keeps its spawns.
     */
    public static boolean eventSpawn(String world, String name) {
        return name != null && EVENT_MOBS.contains(name) && !instance(world);
    }

    /** Whether {@code name} is one an event shares with a region ({@link #EVENT_PACK}) in the open world {@code world}. */
    public static boolean packMob(String world, String name) {
        return name != null && EVENT_PACK.contains(name) && !instance(world);
    }

    private static boolean instance(String world) {
        return MapWorld.isDungeon(world) || MapWorld.isConquest(world) || MapWorld.isVillage(world);
    }

    /** A mob the map of {@code world} does not record as a spawn: a loot slime or a rift / gateway spawn. */
    public static boolean chanceSpawn(String world, String name) {
        return lootSlime(name) || eventSpawn(world, name);
    }

    /** Whether the area was recorded for a chance spawn ({@link #chanceSpawn}): its base name or any full name seen in it. */
    public static boolean chanceArea(String world, SpawnArea a) {
        boolean hit = lootSlime(a.base);
        for (String n : a.names.keySet()) hit |= chanceSpawn(world, n);
        return hit;
    }

    /** Drops the areas recorded for chance spawns, and the pack mobs ({@link #EVENT_PACK}) beside an event area; returns how many went. */
    public int dropChanceSpawns() {
        List<SpawnArea> drop = new ArrayList<>();
        List<double[]> anchors = new ArrayList<>();
        for (SpawnArea a : areas) {
            if (chanceArea(world, a)) drop.add(a);
            if (eventArea(a)) anchors.add(new double[] {a.centerX(), a.centerZ()});
        }
        for (SpawnArea a : areas)
            if (!drop.contains(a) && packArea(a) && near(anchors, a.centerX(), a.centerZ())) drop.add(a);
        for (SpawnArea a : drop) {
            areas.remove(a);
            grid.remove(a);
            for (String u : a.uuids) byUuid.remove(u);
        }
        if (!drop.isEmpty()) touch();
        return drop.size();
    }

    private boolean eventArea(SpawnArea a) {
        for (String n : a.names.keySet()) if (eventSpawn(world, n)) return true;
        return false;
    }

    private boolean packArea(SpawnArea a) {
        for (String n : a.names.keySet()) if (packMob(world, n)) return true;
        return false;
    }

    /** Whether any anchor ({@code {x, z}}) is within {@value #PACK_RADIUS} blocks of (x, z). */
    static boolean near(List<double[]> anchors, double x, double z) {
        for (double[] p : anchors) if (Math.hypot(p[0] - x, p[1] - z) <= PACK_RADIUS) return true;
        return false;
    }

    /** Drops the areas of the world's ignored mobs ({@link DungeonMobs}) by base or any full name; returns how many went. */
    public int dropIgnored() {
        if (!DungeonMobs.any(world)) return 0;
        List<SpawnArea> drop = new ArrayList<>();
        for (SpawnArea a : areas) {
            boolean hit = DungeonMobs.ignored(world, a.base);
            for (String n : a.names.keySet()) hit |= DungeonMobs.ignored(world, n);
            if (hit) drop.add(a);
        }
        for (SpawnArea a : drop) {
            areas.remove(a);
            grid.remove(a);
            for (String u : a.uuids) byUuid.remove(u);
        }
        if (!drop.isEmpty()) touch();
        return drop.size();
    }

    /**
     * Re-classifies stored areas whose mob is a named elite ({@link NamedElites}): its plate was not bold (so the area has no elite flag) and
     * the base-name rule cut its first word ("Harbinger of Chaos" -> "of Chaos"). The area becomes elite with the full name as base. Returns how
     * many changed; the next merge pass joins areas that now are one kind.
     */
    public int reclassifyNamed(Map<String, Integer> named) {
        int n = 0;
        for (SpawnArea a : areas) {
            String name = null;
            for (String nm : a.names.keySet())
                if (NamedElites.match(named, nm) != null) {
                    name = nm;
                    break;
                }
            if (name == null) continue;
            if (a.elite && a.base.equals(name)) continue;
            a.base = name;
            a.elite = true;
            n++;
        }
        if (n > 0) {
            fullMerge = true;
            merge();
            touch();
        }
        return n;
    }

    /**
     * Drops the areas of the world's bosses that have a fixed fight spot ({@link DungeonBosses}); those were recorded wherever the boss talked.
     * Returns how many went; the set is dirty then, so the normal save writes the file without them.
     */
    public int dropFixedBosses() {
        if (DungeonBosses.of(world).isEmpty()) return 0;
        List<SpawnArea> drop = new ArrayList<>();
        for (SpawnArea a : areas) {
            boolean hit = DungeonBosses.isFixedBoss(world, a.base);
            for (String n : a.names.keySet()) hit |= DungeonBosses.isFixedBoss(world, n);
            if (hit) drop.add(a);
        }
        for (SpawnArea a : drop) {
            areas.remove(a);
            grid.remove(a);
            for (String u : a.uuids) byUuid.remove(u);
        }
        if (!drop.isEmpty()) touch();
        return drop.size();
    }

    public SpawnArea areaOf(String uuid) {
        return byUuid.get(uuid);
    }

    /** One sample of the live mobs at {@code now} with the player at (px, pz); returns the first sightings in it. */
    public List<Sighting> observe(Collection<LiveMob> live, double px, double pz, long now) {
        List<Sighting> out = new ArrayList<>();
        for (SpawnArea a : areas) {
            if (a.pending.isEmpty()) continue;
            if (a.distance(px, pz) > WATCH) for (long[] k : a.pending) k[1] = 0;
        }
        Map<SpawnArea, Boolean> touched = new IdentityHashMap<>();
        Map<String, LiveMob> mobs = new LinkedHashMap<>();
        List<double[]> anchors = new ArrayList<>(); // the event mobs in view: the pack mobs beside them are the event's
        for (LiveMob m : live) if (eventSpawn(world, m.name())) anchors.add(new double[] {m.x(), m.z()});
        for (LiveMob m : live)
            if (!fixedBoss(m)
                    && !ignored(m)
                    && !chanceSpawn(world, m.name())
                    && !lootSlime(m.base())
                    && !(packMob(world, m.name()) && near(anchors, m.x(), m.z())))
                mobs.putIfAbsent(m.uuid(), m); // a boss with a fixed fight spot is not observed
        for (LiveMob m : mobs.values()) {
            SpawnArea a = byUuid.get(m.uuid());
            if (a != null) {
                if (a.lastSeen != now) {
                    a.lastSeen = now;
                    markDirty();
                }
                if (m.level() > 0
                        && awaitingLevel.remove(
                                m.uuid())) { // first seen before its plate showed a level: counted now, once
                    a.levels.merge(m.level(), 1, Integer::sum);
                    markDirty();
                }
                if (a.types.isEmpty() && m.type() != null) {
                    a.types.merge(m.type(), 1, Integer::sum); // an area saved before types were kept learns its head
                    touch();
                }
                continue;
            }
            a = nearest(m);
            if (a == null)
                a = flippable(
                        m); // a mob of the other kind next to an area whose elite flag is uncertain: that area follows
            // it
            if (a == null) {
                a = new SpawnArea(nextId++, m.base(), m.tier(), m.elite(), m.x(), m.y(), m.z());
                a.firstSeen = now;
                areas.add(a);
                file(a);
                touched.put(a, true);
            } else if (a.extend(m.x(), m.y(), m.z())) {
                file(a);
                touched.put(a, true);
            }
            a.uuids.add(m.uuid());
            byUuid.put(m.uuid(), a);
            if (m.level() > 0) a.levels.merge(m.level(), 1, Integer::sum);
            else awaitLevel(m.uuid());
            a.names.merge(m.name(), 1, Integer::sum);
            if (m.type() != null) a.types.merge(m.type(), 1, Integer::sum);
            a.lastSeen = now;
            out.add(new Sighting(a.id, m, respawnSample(a, now)));
            touch();
        }
        long mergeT = MapPerf.start();
        merge(touched.keySet());
        MapPerf.end(MapPerf.Sub.SPAWN_MERGE, mergeT);
        Map<SpawnArea, Integer> counts = new HashMap<>();
        for (String u : mobs.keySet()) {
            SpawnArea a = byUuid.get(u);
            if (a != null) counts.merge(a, 1, Integer::sum);
        }
        counts.forEach((a, n) -> {
            if (n > a.peakAlive) {
                a.peakAlive = n;
                markDirty();
            }
            if (a.lastSeen != now) {
                a.lastSeen = now;
                markDirty();
            }
        });
        return out;
    }

    /** The oldest usable pending kill of the area becomes a sample; others that are stale or unwatched are dropped. */
    private long respawnSample(SpawnArea a, long now) {
        long sample = -1;
        Iterator<long[]> it = a.pending.iterator();
        while (it.hasNext()) {
            long[] k = it.next();
            boolean stale = now - k[0] > MAX_RESPAWN_MS;
            if (stale || k[1] == 0) {
                it.remove();
                continue;
            }
            if (sample < 0) {
                sample = now - k[0];
                a.addSample(sample);
                touch();
                it.remove();
            }
        }
        return sample;
    }

    /** A kill of a known mob (attributed to you): counted in its area and remembered for the respawn estimate. Null for an unknown UUID. */
    public SpawnArea kill(String uuid, long now) {
        SpawnArea a = byUuid.get(uuid);
        if (a == null) return null;
        a.kills++;
        a.pending.add(new long[] {now, 1});
        while (a.pending.size() > MAX_PENDING) a.pending.remove(0);
        touch();
        return a;
    }

    /** The area of the mob's kind that is nearest to it within {@value #JOIN} blocks (and {@value #VERT} high), else null (ties: the lower id). */
    SpawnArea nearest(LiveMob m) {
        SpawnArea[] best = {null};
        double[] bd = {Double.MAX_VALUE};
        grid.query(m.x() - JOIN - 1, m.z() - JOIN - 1, m.x() + JOIN + 1, m.z() + JOIN + 1, a -> {
            if (!a.sameKind(m.base(), m.tier(), m.elite())) return;
            double d = a.distance(m.x(), m.z());
            if (d <= JOIN && a.vGap(m.y()) <= VERT && (d < bd[0] || d == bd[0] && a.id < best[0].id)) {
                bd[0] = d;
                best[0] = a;
            }
        });
        return best[0];
    }

    /**
     * The nearest area of the mob's base name and tier within {@value #JOIN} blocks whose elite flag is uncertain ({@link SpawnArea#flip})
     * and differs from the mob's: it takes the mob's flag (the latest sighting outside a hot zone wins, in either direction), else null.
     */
    private SpawnArea flippable(LiveMob m) {
        SpawnArea[] best = {null};
        double[] bd = {Double.MAX_VALUE};
        grid.query(m.x() - JOIN - 1, m.z() - JOIN - 1, m.x() + JOIN + 1, m.z() + JOIN + 1, a -> {
            if (!a.flip || a.elite == m.elite() || !a.base.equals(m.base()) || a.tier != m.tier()) return;
            double d = a.distance(m.x(), m.z());
            if (d <= JOIN && a.vGap(m.y()) <= VERT && (d < bd[0] || d == bd[0] && a.id < best[0].id)) {
                bd[0] = d;
                best[0] = a;
            }
        });
        if (best[0] != null) setElite(best[0], m.elite());
        return best[0];
    }

    /** Sets an area's elite flag (it stays {@link SpawnArea#flip flippable}); the next merge pass covers every area, as two areas may now be one kind. */
    public void setElite(SpawnArea a, boolean elite) {
        if (a.elite == elite && a.flip) return;
        a.elite = elite;
        a.flip = true;
        fullMerge = true;
        touch();
    }

    /** Merges areas of one kind whose boxes are within {@value #MERGE} blocks, repeatedly; re-files every box first (all areas are checked). */
    void merge() {
        grid.clear();
        for (SpawnArea a : areas) file(a);
        fullMerge = false;
        merge(new ArrayList<>(areas));
    }

    /**
     * Merges the given areas (those that were created or grew) with their neighbours until no pair is within
     * {@value #MERGE} blocks. Only pairs that involve a changed area can have come within reach, and merging is
     * confluent (a merge only grows a box), so this ends in the same areas as checking every pair.
     */
    private void merge(Collection<SpawnArea> changed) {
        ArrayDeque<SpawnArea> work = new ArrayDeque<>();
        if (fullMerge) {
            fullMerge = false;
            work.addAll(areas);
        } else {
            work.addAll(changed);
        }
        Map<SpawnArea, Boolean> gone = new IdentityHashMap<>();
        while (!work.isEmpty()) {
            SpawnArea a = work.poll();
            if (gone.containsKey(a)) continue;
            SpawnArea[] hit = {null};
            grid.query(a.minX - MERGE - 1, a.minZ - MERGE - 1, a.maxX + MERGE + 1, a.maxZ + MERGE + 1, b -> {
                if (b == a || gone.containsKey(b) || !a.sameKind(b) || a.gap(b) > MERGE || a.vGap(b) > VERT) return;
                if (hit[0] == null || b.id < hit[0].id) hit[0] = b;
            });
            SpawnArea b = hit[0];
            if (b == null) continue;
            SpawnArea keep = a.id <= b.id ? a : b, drop = keep == a ? b : a;
            keep.absorb(drop);
            areas.remove(drop);
            grid.remove(drop);
            gone.put(drop, true);
            file(keep);
            for (String u : drop.uuids) byUuid.put(u, keep);
            touch();
            work.add(keep);
        }
    }
}
