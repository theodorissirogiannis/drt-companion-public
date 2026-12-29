package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.feature.map.obs.CatchMatcher;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ponds of one map world and the rules that build them. Pure (no Minecraft types).
 * <ul>
 * <li>A live fish joins the nearest pond whose area is within {@value #JOIN} blocks (horizontally), else it starts a
 *     new pond; the area grows to hold it.</li>
 * <li>Ponds whose areas come within {@value #MERGE} blocks are merged (older id wins, counts add up).</li>
 * <li>Per sample, the fish inside a pond's area are counted by UUID; the pond keeps the maximum ({@code peakFish}).
 *     Distinct UUIDs ever seen are kept as {@code fishUuids}.</li>
 * </ul>
 */
public final class PondSet {

    public static final double JOIN = 24.0, MERGE = 8.0, VERT = 8.0;
    /** A catch without a removed fish is credited to a pond this close to the player. */
    public static final double UNMATCHED_RADIUS = 32.0;

    /** A live fish: stable UUID and position. */
    public record Fish(String uuid, double x, double y, double z, String variant) {
        /** A fish whose variant was not read (distance rules only; it joins any pond). */
        public Fish(String uuid, double x, double y, double z) {
            this(uuid, x, y, z, null);
        }
    }

    public final String world;
    final List<PondData> ponds = new ArrayList<>();

    /** The ponds, as a read-only view. */
    public List<Pond> ponds() {
        return Collections.<Pond>unmodifiableList(ponds);
    }

    int nextId = 1;
    /** Changed since the last save. */
    boolean dirty;
    /** Bumped on every change (unlike {@code dirty}, a save never resets it): the map's spatial index rebuilds when it moves. */
    private long version;

    public long version() {
        return version;
    }

    /** Only saved data changed (counters, last seen): the map draws the same, so the version stays. */
    private void markDirty() {
        dirty = true;
    }

    private void touch() {
        dirty = true;
        version++;
    }

    public PondSet(String world) {
        this.world = world;
    }

    /** One sample of the live fish at {@code now} without water-body knowledge (distance rules only). */
    public void observe(Collection<Fish> live, long now) {
        observe(live, now, null);
    }

    /**
     * One sample of the live fish at {@code now}. A fish whose water body is known ({@code bodies}) joins the pond of that
     * body (ponds that turn out to share the body merge, oldest id wins; the area becomes the body's bounds); otherwise it
     * joins the nearest pond within {@value #JOIN} blocks horizontally and {@value #VERT} vertically, else starts one.
     * The count is the most distinct fish in one sample inside each pond.
     */
    public void observe(Collection<Fish> live, long now, WaterBodies.Lookup bodies) {
        if (live.isEmpty()) return;
        Map<String, PondData> assigned = new HashMap<>();
        for (Fish f : live) {
            if (FishVariants.isDefault(f.variant()))
                continue; // vanilla's default shows before the server's data: read it again next poll
            WaterBodies.Body body = bodies == null ? null : bodies.bodyOf(f.x(), f.y(), f.z());
            PondData p = body == null ? null : pondOfBody(body, f);
            if (p == null) {
                p = nearestFor(f.x(), f.y(), f.z(), f.variant());
                if (p == null) {
                    p = new PondData(nextId++, world, f.x(), f.y(), f.z());
                    ponds.add(p);
                    touch();
                } else if (p.extend(f.x(), f.y(), f.z())) {
                    touch();
                }
            } else if (p.extend(f.x(), f.y(), f.z())) {
                touch();
            }
            if (f.variant() != null) {
                if (p.variant == null) {
                    p.variant = f.variant();
                    touch();
                }
                if (!f.variant().equals(p.fishVariants.put(f.uuid(), f.variant()))) touch();
            }
            if (p.sight(f.x(), f.z())) touch();
            else markDirty();
            p.lastX = f.x();
            p.lastY = f.y();
            p.lastZ = f.z();
            p.hasLast = true;
            if (p.fishUuids.add(f.uuid())) markDirty();
            assigned.put(f.uuid(), p);
        }
        merge();
        Map<PondData, Integer> counts = new HashMap<>();
        for (PondData p : assigned.values()) counts.merge(resolve(p), 1, Integer::sum);
        counts.forEach((p, n) -> {
            if (n > p.peakFish) {
                p.peakFish = n;
                markDirty();
            }
            p.lastSeen = now;
            markDirty();
        });
    }

    /** The surviving pond when {@code p} was merged away during this sample. */
    private PondData resolve(PondData p) {
        if (ponds.contains(p)) return p;
        for (PondData q : ponds) if (q.fishUuids.containsAll(p.fishUuids)) return q;
        return p;
    }

    /** The pond of a water body: the one already bound to it, else every pond sitting in it merged into the oldest, else a new pond. */
    private PondData pondOfBody(WaterBodies.Body b, Fish f) {
        PondData keep = null;
        for (PondData p : new ArrayList<>(ponds)) {
            if (!p.accepts(f.variant()) || keep != null && !keep.accepts(p.variant))
                continue; // another variant is another pond, even in one body
            boolean in = p.bodyId == b.id
                    || (p.hasLast && b.containsNear(p.lastX, p.lastY, p.lastZ))
                    || b.containsNear(p.centerX(), p.centerY(), p.centerZ());
            if (!in) continue;
            if (keep == null) {
                keep = p;
            } else {
                PondData older = keep.id <= p.id ? keep : p, newer = older == keep ? p : keep;
                older.absorb(newer);
                ponds.remove(newer);
                keep = older;
                touch();
            }
        }
        if (keep == null) {
            keep = new PondData(nextId++, world, f.x(), f.y(), f.z());
            ponds.add(keep);
            touch();
        }
        keep.bodyId = b.id;
        if (keep.extendTo(b)) touch();
        return keep;
    }

    /** Takes in a lower layer (a map pack's ponds): a pond whose area meets one of this set is skipped, the others are added under new ids. */
    public void mergeUnder(PondSet pack) {
        for (PondData p : pack.ponds) {
            boolean covered = false;
            for (PondData q : ponds)
                if (q.gap(p) <= MERGE && q.vGap(p) <= VERT) {
                    covered = true;
                    break;
                }
            if (covered) continue;
            p.id = nextId++;
            p.world = world;
            ponds.add(p);
            touch();
        }
    }

    /** After loading: merges ponds whose areas are within the fish-join distance (no world is loaded to ask about water). */
    void remerge() {
        resplit();
        dropDefaultVariant();
        merge(JOIN);
    }

    /** After loading: ponds whose only variant is vanilla's default (recorded before the fish's real variant arrived) are dropped. */
    void dropDefaultVariant() {
        boolean[] any = {false};
        ponds.removeIf(p -> {
            boolean only = FishVariants.isDefault(p.variant)
                    && p.fishVariants.values().stream().allMatch(FishVariants::isDefault);
            any[0] |= only;
            return only;
        });
        if (any[0]) touch();
    }

    /**
     * After loading: a pond whose stored fish show more than one variant is split into one pond per variant (same area; the
     * most numerous variant keeps the id, the others get new ids). Peak counts are capped at the fish each variant has; the
     * catches go to the pond whose DR species they name, else stay with the first.
     */
    void resplit() {
        for (PondData p : new ArrayList<>(ponds)) {
            Map<String, Set<String>> by = new LinkedHashMap<>();
            p.fishVariants.forEach(
                    (uuid, v) -> by.computeIfAbsent(v, k -> new HashSet<>()).add(uuid));
            if (by.size() < 2) continue;
            String main = null;
            for (Map.Entry<String, Set<String>> e : by.entrySet())
                if (main == null || e.getValue().size() > by.get(main).size()) main = e.getKey();
            int peak = p.peakFish;
            for (Map.Entry<String, Set<String>> e : by.entrySet()) {
                PondData q = e.getKey().equals(main) ? p : new PondData(nextId++, world, p.minX, p.minY, p.minZ);
                if (q != p) {
                    q.extend(p.maxX, p.maxY, p.maxZ);
                    q.lastSeen = p.lastSeen;
                    ponds.add(q);
                }
                q.variant = e.getKey();
                q.fishUuids.clear();
                q.fishUuids.addAll(e.getValue());
                q.fishVariants.clear();
                for (String u : e.getValue()) q.fishVariants.put(u, e.getKey());
                q.peakFish = Math.min(peak, e.getValue().size());
            }
            FishVariants.Known catchOf = null;
            for (String sp : p.species.keySet())
                if (FishVariants.ofSpecies(sp) != null) {
                    catchOf = FishVariants.ofSpecies(sp);
                    break;
                }
            if (catchOf != null && !catchOf.key().equals(main)) {
                for (PondData q : ponds)
                    if (catchOf.key().equals(q.variant) && q != p) { // move the catch data to the pond of its species
                        q.catches = p.catches;
                        q.unmatched = p.unmatched;
                        q.firstCatch = p.firstCatch;
                        q.lastCatch = p.lastCatch;
                        q.species.putAll(p.species);
                        q.items.putAll(p.items);
                        p.catches = p.unmatched = 0;
                        p.firstCatch = p.lastCatch = 0;
                        p.species.clear();
                        p.items.clear();
                        break;
                    }
            }
            touch();
        }
    }

    /** The pond whose area is nearest to the fish within {@value #JOIN} blocks horizontally and {@value #VERT} vertically, else null. */
    public PondData nearestFor(double x, double y, double z, String variant) {
        PondData best = null;
        double bd = Double.MAX_VALUE;
        for (PondData p : ponds) {
            if (!p.accepts(variant)) continue;
            double d = p.distance(x, z);
            if (d <= JOIN && p.vGap(y) <= VERT && d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    /** The pond whose area is nearest to the point (inside wins), within {@code maxDist}, else null. */
    public PondData nearest(double x, double z, double maxDist) {
        PondData best = null;
        double bd = Double.MAX_VALUE;
        for (PondData p : ponds) {
            double d = p.distance(x, z);
            if (d <= maxDist && d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    /** Merges ponds whose areas are within {@value #MERGE} blocks, repeatedly. */
    void merge() {
        merge(MERGE);
    }

    void merge(double maxGap) {
        boolean again = true;
        while (again) {
            again = false;
            outer:
            for (int i = 0; i < ponds.size(); i++) {
                for (int j = i + 1; j < ponds.size(); j++) {
                    if (ponds.get(i).gap(ponds.get(j)) <= maxGap
                            && ponds.get(i).vGap(ponds.get(j)) <= VERT
                            && ponds.get(i).accepts(ponds.get(j).variant)) {
                        PondData keep = ponds.get(i).id <= ponds.get(j).id ? ponds.get(i) : ponds.get(j);
                        PondData gone = keep == ponds.get(i) ? ponds.get(j) : ponds.get(i);
                        keep.absorb(gone);
                        ponds.remove(gone);
                        touch();
                        again = true;
                        break outer;
                    }
                }
            }
        }
    }

    /**
     * Credits a catch: to the pond at the removed fish's last position, or (no fish) to the nearest pond within
     * {@value #UNMATCHED_RADIUS} blocks of the player as unmatched. Returns the pond, or null when none is close.
     */
    public PondData credit(CatchMatcher.Result r) {
        boolean matched = r.fish() != null;
        PondData p = matched ? nearest(r.fish().x(), r.fish().z(), JOIN) : nearest(r.px(), r.pz(), UNMATCHED_RADIUS);
        if (p == null) return null;
        p.addCatch(r.catchLine(), r.t(), matched);
        touch();
        return p;
    }
}
