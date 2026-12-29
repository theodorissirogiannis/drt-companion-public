package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.feature.map.obs.DungeonBosses;
import com.drtheory.companion.feature.map.obs.api.Bounds;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * One observed mob spawn area: where mobs of one base name and tier were first seen (a box that only grows by first
 * sightings, not by where they later chased the player), and what we know of the pack. Pure (no Minecraft types).
 * <ul>
 * <li>{@link #peakAlive}: the most distinct live UUIDs of the area in one sample. Counting UUIDs alive <i>now</i>, not
 *     sightings, means walking away and back, re-rendering or relogging (same UUID, new entity id) never inflates it.</li>
 * <li>{@link #uuids}: every UUID ever seen in the area ({@code seenMobs}); {@link #kills}: mobs of the area that
 *     died or vanished shortly after you hit them.</li>
 * <li>{@link #respawnMs}: one sample per respawn: the time from a kill in the area to the next NEW UUID that appeared
 *     there while the player had stayed close the whole time (see {@link SpawnSet}); {@link #respawnEstimate} is the median.</li>
 * </ul>
 */
final class SpawnAreaData implements SpawnArea {

    /** At most this many respawn samples are kept (the newest). */
    static final int MAX_SAMPLES = 50;

    int id;
    String base; // changes only through SpawnSet.reclassifyNamed
    final int tier;
    /** Bold name: an elite (kept apart from the plain mobs of the same name). Changes only through {@link SpawnSet#setElite} (a hot zone makes ordinary mobs elite). */
    boolean elite;
    /**
     * The elite flag of this area is uncertain (a hot zone's event makes ordinary mobs elite, see {@link HotZone}): the area follows its
     * latest sightings outside a hot zone, so a mob of the other kind seen next to it flips it instead of starting a second area.
     */
    boolean flip;

    double minX, maxX, minY, maxY, minZ, maxZ;
    int peakAlive, kills;
    long firstSeen, lastSeen;
    final Set<String> uuids = new HashSet<>();
    /** Mobs seen by level ("15" -> 7), ascending. */
    final Map<Integer, Integer> levels = new TreeMap<>();
    /** Mobs seen by full name ("Gloomy Bandit" -> 3), the evidence for the base-name rule. */
    final Map<String, Integer> names = new LinkedHashMap<>();
    /** Mobs seen by entity type id ("minecraft:zombie" -> 5): picks the head icon; empty for areas saved before this was kept. */
    final Map<String, Integer> types = new LinkedHashMap<>();

    final List<Long> respawnMs = new ArrayList<>();
    /** Kills not yet followed by a new mob: {time, 1 while the player stayed within reach (0 = lost)}. */
    final List<long[]> pending = new ArrayList<>();

    SpawnAreaData(int id, String base, int tier, boolean elite, double x, double y, double z) {
        this.id = id;
        this.base = base;
        this.tier = tier;
        this.elite = elite;
        minX = maxX = x;
        minY = maxY = y;
        minZ = maxZ = z;
    }

    /** One synthetic named-elite area for a boss at its fight spot (negative id: never saved, never merged). */
    static SpawnAreaData ofBoss(DungeonBosses.Boss b, int index) {
        SpawnAreaData a = new SpawnAreaData(-(index + 1), b.name(), b.tier(), true, b.x(), b.y(), b.z());
        a.names.put(b.name(), 1);
        a.setPeakAlive(1);
        return a;
    }

    boolean sameKind(String base, int tier, boolean elite) {
        return this.base.equals(base) && this.tier == tier && this.elite == elite;
    }

    boolean sameKind(SpawnAreaData o) {
        return sameKind(o.base, o.tier, o.elite);
    }

    Bounds bounds() {
        return new Bounds(minX, maxX, minY, maxY, minZ, maxZ);
    }

    /** Grows the area to hold the point; returns whether it changed. */
    boolean extend(double x, double y, double z) {
        Bounds b = bounds(), grown = b.extend(x, y, z);
        if (grown == b) return false;
        minX = grown.minX();
        maxX = grown.maxX();
        minY = grown.minY();
        maxY = grown.maxY();
        minZ = grown.minZ();
        maxZ = grown.maxZ();
        return true;
    }

    @Override
    public double centerX() {
        return bounds().centerX();
    }

    @Override
    public double centerY() {
        return bounds().centerY();
    }

    @Override
    public double centerZ() {
        return bounds().centerZ();
    }

    /** Horizontal distance from the point to the area box (0 inside). */
    double distance(double x, double z) {
        return bounds().distance(x, z);
    }

    /** Vertical gap between the area's heights and a height (0 inside). */
    @Override
    public double vGap(double y) {
        return bounds().vGap(y);
    }

    /** Horizontal gap between the two boxes (0 when they overlap). */
    double gap(SpawnAreaData o) {
        return bounds().gap(o.bounds());
    }

    double vGap(SpawnAreaData o) {
        return bounds().vGap(o.bounds());
    }

    /** The entity type seen most in this area (ties: first seen), or null when none was recorded. */
    @Override
    public String mainType() {
        String best = null;
        int n = 0;
        for (Map.Entry<String, Integer> e : types.entrySet()) {
            if (e.getValue() > n) {
                n = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    /** Median respawn time in ms, or -1 without samples. */
    @Override
    public long respawnEstimate() {
        if (respawnMs.isEmpty()) return -1;
        List<Long> s = new ArrayList<>(respawnMs);
        s.sort(null);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }

    /** Whether the area is drawn on that layer: always on the surface, on a band when it overlaps the area's heights, never on caves. */
    @Override
    public boolean visibleOn(String layer) {
        return bounds().visibleOn(layer);
    }

    void addSample(long ms) {
        respawnMs.add(ms);
        while (respawnMs.size() > MAX_SAMPLES) respawnMs.remove(0);
    }

    /** Adds the other area's data into this one (box, UUIDs, counts, samples). */
    void absorb(SpawnAreaData o) {
        extend(o.minX, o.minY, o.minZ);
        extend(o.maxX, o.maxY, o.maxZ);
        peakAlive = Math.max(peakAlive, o.peakAlive);
        kills += o.kills;
        firstSeen = firstSeen == 0 ? o.firstSeen : o.firstSeen == 0 ? firstSeen : Math.min(firstSeen, o.firstSeen);
        lastSeen = Math.max(lastSeen, o.lastSeen);
        uuids.addAll(o.uuids);
        o.levels.forEach((k, v) -> levels.merge(k, v, Integer::sum));
        o.names.forEach((k, v) -> names.merge(k, v, Integer::sum));
        o.types.forEach((k, v) -> types.merge(k, v, Integer::sum));
        for (long s : o.respawnMs) addSample(s);
        pending.addAll(o.pending);
        flip |= o.flip;
    }

    void setPeakAlive(int v) {
        peakAlive = v;
    }

    @Override
    public int id() {
        return id;
    }

    @Override
    public String base() {
        return base;
    }

    @Override
    public int tier() {
        return tier;
    }

    @Override
    public boolean elite() {
        return elite;
    }

    @Override
    public double minX() {
        return minX;
    }

    @Override
    public double maxX() {
        return maxX;
    }

    @Override
    public double minY() {
        return minY;
    }

    @Override
    public double maxY() {
        return maxY;
    }

    @Override
    public double minZ() {
        return minZ;
    }

    @Override
    public double maxZ() {
        return maxZ;
    }

    @Override
    public int peakAlive() {
        return peakAlive;
    }

    @Override
    public int kills() {
        return kills;
    }

    @Override
    public Set<String> uuids() {
        return Collections.unmodifiableSet(uuids);
    }

    @Override
    public Map<Integer, Integer> levels() {
        return Collections.unmodifiableMap(levels);
    }

    @Override
    public Map<String, Integer> names() {
        return Collections.unmodifiableMap(names);
    }

    @Override
    public Map<String, Integer> types() {
        return Collections.unmodifiableMap(types);
    }

    @Override
    public List<Long> respawnMs() {
        return Collections.unmodifiableList(respawnMs);
    }
}
