package com.drtheory.companion.feature.map.obs.ores;

import com.drtheory.companion.feature.map.obs.ores.api.OreExposure;
import com.drtheory.companion.feature.map.obs.ores.api.OreVein;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ore veins of one map world and the rules that keep them up to date. Pure (no Minecraft types).
 * <ul>
 * <li>{@link #scanned} takes the clusters found in one chunk and reconciles them with what that chunk held before: a
 *     new cluster that overlaps (boxes grown by one block) an old part of the same type replaces it, live parts first;
 *     one that overlaps a gone part revives it (the vein is back); one that overlaps nothing starts a new vein; an old live part
 *     with no match is gone. Matching is by place, not by identity, so a vein that was partly mined stays the same
 *     vein.</li>
 * <li>A vein with no live part is mined (time kept); one that has blocks again after being mined is back
 *     ({@link OreVeinData#backAt}).</li>
 * <li>Merge through the per-chunk index ({@code byChunk}): after a chunk is scanned each of its new parts is tested against
 *     the parts in its chunk and the 8 neighbours (same type, boxes at most {@value OreCluster#MERGE_DISTANCE} blocks apart) and the veins
 *     they belong to are merged (older id wins), whichever chunk was scanned first. A new cluster that bridges two old
 *     parts of one chunk merges their veins too. Different types (the deepslate and plain variant of a vanilla ore are
 *     different DR ores) never merge.</li>
 * </ul>
 */
public final class OreSet {

    /** A vein's {@code lastSeen} is only re-saved this often when nothing else changed. */
    static final long SEEN_SAVE_MS = 60_000L;

    public final String world;
    final List<OreVeinData> veins = new ArrayList<>();
    int nextId = 1;
    /** Changed since the last save. */
    boolean dirty;
    /** Bumped on every change (unlike {@code dirty}, a save never resets it): the map's spatial index rebuilds when it moves. */
    private long version;

    public long version() {
        return version;
    }

    private void touch() {
        dirty = true;
        version++;
    }

    private final Map<Long, List<OreCluster>> byChunk = new HashMap<>();

    public OreSet(String world) {
        this.world = world;
    }

    /** A deep copy of the veins for saving on another thread. */
    OreSet snapshot() {
        OreSet s = new OreSet(world);
        s.nextId = nextId;
        for (OreVeinData v : veins) s.veins.add(v.snapshot());
        return s;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** Rebuilds the chunk index and the cluster -> vein links (after loading). */
    void reindex() {
        byChunk.clear();
        for (OreVeinData v : veins)
            for (OreCluster p : v.parts) {
                p.vein = v;
                byChunk.computeIfAbsent(key(p.cx, p.cz), k -> new ArrayList<>()).add(p);
            }
    }

    /**
     * Joins veins of one type whose parts are within {@value OreCluster#MERGE_DISTANCE} blocks of each other (union-find over the parts,
     * older id wins), across chunks; run after loading so files written under a tighter rule are merged, not discarded.
     * Returns whether anything merged.
     */
    boolean recluster() {
        boolean any = false, again = true;
        while (again) {
            again = false;
            outer:
            for (OreVeinData a : veins) {
                for (OreVeinData b : veins) {
                    if (a.id >= b.id || !a.type.equals(b.type)) continue;
                    for (OreCluster p : a.parts)
                        for (OreCluster q : b.parts) {
                            if (!p.touches(q)) continue;
                            absorb(a, b);
                            any = again = true;
                            break outer;
                        }
                }
            }
        }
        if (any) {
            reindex();
            touch();
        }
        return any;
    }

    /** Takes in a lower layer (a map pack's veins): a vein within {@value OreCluster#MERGE_DISTANCE} blocks of a live vein of its type is skipped, the others are added under new ids. */
    public void mergeUnder(OreSet pack) {
        for (OreVeinData v : pack.veins) {
            boolean covered = false;
            for (OreVeinData l : veins) {
                if (!l.type.equals(v.type)) continue;
                for (OreCluster a : l.parts)
                    for (OreCluster b : v.parts) if (a.gap(b) <= OreCluster.GAP) covered = true;
            }
            if (covered) continue;
            v.id = nextId++;
            veins.add(v);
            touch();
        }
        reindex();
    }

    /** The vein with that id, or null. */
    public OreVeinData byId(int id) {
        for (OreVeinData v : veins) if (v.id == id) return v;
        return null;
    }

    /**
     * An ore block of {@code type} at (x, y, z) was broken (it changed into something that is not that ore): counted in the vein of that
     * type whose box, grown by one block, holds the position (a live part first). Returns that vein, or null when no known vein is there.
     */
    public OreVeinData oreMined(String type, int x, int y, int z) {
        OreVeinData best = null;
        for (boolean live : new boolean[] {true, false}) {
            for (OreVeinData v : veins) {
                if (!v.type.equals(type)) continue;
                for (OreCluster p : v.parts) {
                    if (p.gone == live
                            || x < p.minX - 1
                            || x > p.maxX + 1
                            || y < p.minY - 1
                            || y > p.maxY + 1
                            || z < p.minZ - 1
                            || z > p.maxZ + 1) continue;
                    best = v;
                    break;
                }
                if (best != null) break;
            }
            if (best != null) break;
        }
        if (best == null) return null;
        best.minedCount++;
        touch();
        return best;
    }

    /**
     * A chunk was scanned at {@code now}: {@code blocks} are its exposed ore blocks (all ore in the chunk, every height).
     * @return whether anything worth saving changed
     */
    public boolean scanned(int cx, int cz, List<OreExposure.OreBlock> blocks, long now) {
        return scannedClusters(cx, cz, OreCluster.find(cx, cz, blocks), now);
    }

    /** As {@link #scanned}, with the blocks already grouped into the chunk's clusters. */
    boolean scannedClusters(int cx, int cz, List<OreCluster> found, long now) {
        boolean changed = false;
        List<OreCluster> old = byChunk.computeIfAbsent(key(cx, cz), k -> new ArrayList<>());
        List<OreCluster> before = new ArrayList<>(old);
        Set<OreCluster> matched = new HashSet<>();
        List<OreCluster> mine = new ArrayList<>(found);
        Set<OreVeinData> touched = new HashSet<>();
        List<OreCluster> fresh = new ArrayList<>();
        for (boolean wantGone : new boolean[] {false, true}) { // live parts first, then gone ones (back)
            for (Iterator<OreCluster> it = mine.iterator(); it.hasNext(); ) {
                OreCluster n = it.next();
                OreCluster best = null;
                for (OreCluster o : before) {
                    if (matched.contains(o) || o.gone != wantGone || !o.type.equals(n.type) || !o.overlaps(n)) continue;
                    if (best == null || dist(o, n) < dist(best, n)) best = o;
                }
                if (best == null) continue;
                it.remove();
                matched.add(best);
                n.vein = best.vein;
                int i = best.vein.parts.indexOf(best);
                best.vein.parts.set(i, n);
                old.set(old.indexOf(best), n);
                changed |= best.gone
                        || best.count != n.count
                        || best.minX != n.minX
                        || best.maxX != n.maxX
                        || best.minY != n.minY
                        || best.maxY != n.maxY
                        || best.minZ != n.minZ
                        || best.maxZ != n.maxZ
                        || best.nearSurface != n.nearSurface;
                touched.add(n.vein);
                fresh.add(n);
            }
        }
        for (OreCluster n : mine) { // no old part there: a new vein
            OreVeinData v = new OreVeinData(nextId++, n.type);
            v.firstSeen = now;
            v.parts.add(n);
            n.vein = v;
            veins.add(v);
            old.add(n);
            touched.add(v);
            fresh.add(n);
            changed = true;
        }
        // A new cluster that bridges several old live parts (a block now joins two veins): they become one vein, oldest
        // id.
        for (OreCluster n : new ArrayList<>(fresh)) {
            if (n.gone) continue;
            for (OreCluster o : before) {
                if (matched.contains(o) || o.gone || !o.type.equals(n.type) || !o.overlaps(n)) continue;
                matched.add(o);
                old.remove(o);
                OreVeinData ov = o.vein;
                ov.parts.remove(o);
                if (ov != n.vein) {
                    OreVeinData keep = n.vein.id <= ov.id ? n.vein : ov, drop = keep == n.vein ? ov : n.vein;
                    absorb(keep, drop);
                    touched.remove(drop);
                    touched.add(keep);
                } else {
                    touched.add(ov);
                }
                changed = true;
            }
        }
        for (OreCluster o : before) {
            if (matched.contains(o) || o.gone) continue;
            o.gone = true; // not there any more: mined
            o.count = 0;
            o.edge = new long[0];
            touched.add(o.vein);
            changed = true;
        }
        for (OreCluster n : fresh) changed |= mergeAround(n, touched);
        for (OreVeinData v : touched) v.invalidate();
        for (OreVeinData v : veins) if (v.parts.isEmpty()) v.invalidate();
        for (OreVeinData v : touched) if (veins.contains(v)) changed |= settle(v, now);
        if (old.isEmpty()) byChunk.remove(key(cx, cz));
        if (changed) touch();
        return changed;
    }

    private static double dist(OreCluster a, OreCluster b) {
        return Math.hypot(a.centerX() - b.centerX(), Math.hypot(a.centerY() - b.centerY(), a.centerZ() - b.centerZ()));
    }

    /** Joins the vein of {@code n} with the veins of touching parts in the 8 neighbouring chunks. */
    private boolean mergeAround(OreCluster n, Set<OreVeinData> touched) {
        boolean merged = false;
        if (n.gone) return false;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                List<OreCluster> there = byChunk.get(key(n.cx + dx, n.cz + dz));
                if (there == null) continue;
                for (OreCluster o : new ArrayList<>(there)) {
                    if (o == n || o.vein == n.vein || !n.touches(o)) continue;
                    OreVeinData keep = n.vein.id <= o.vein.id ? n.vein : o.vein,
                            drop = keep == n.vein ? o.vein : n.vein;
                    absorb(keep, drop);
                    touched.remove(drop);
                    touched.add(keep);
                    merged = true;
                }
            }
        }
        return merged;
    }

    private void absorb(OreVeinData keep, OreVeinData drop) {
        for (OreCluster p : drop.parts) {
            p.vein = keep;
            keep.parts.add(p);
        }
        drop.parts.clear();
        keep.firstSeen = keep.firstSeen == 0
                ? drop.firstSeen
                : drop.firstSeen == 0 ? keep.firstSeen : Math.min(keep.firstSeen, drop.firstSeen);
        keep.lastSeen = Math.max(keep.lastSeen, drop.lastSeen);
        keep.invalidate();
        keep.minedAt = Math.max(keep.minedAt, drop.minedAt);
        keep.minedCount += drop.minedCount;
        keep.backAt = Math.max(keep.backAt, drop.backAt);
        veins.remove(drop);
    }

    /** Mined / back transitions of one vein after its parts changed; returns whether it changed. */
    private boolean settle(OreVeinData v, long now) {
        boolean live = false;
        for (OreCluster p : v.parts) live |= !p.gone;
        boolean changed = false;
        if (live) {
            if (v.lastSeen == 0 || now - v.lastSeen >= SEEN_SAVE_MS) changed = true;
            v.lastSeen = now;
            if (v.mined) {
                v.mined = false;
                v.backAt = now;
                changed = true;
            }
        } else if (!v.mined) {
            v.mined = true;
            v.minedAt = now;
            changed = true;
        }
        return changed;
    }

    public List<OreVein> veins() {
        return Collections.<OreVein>unmodifiableList(veins);
    }
}
