package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.feature.map.obs.CatchParser;
import com.drtheory.companion.feature.map.obs.api.Bounds;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One observed fish pond: the area its tropical fish swim in (a box that only grows), how many fish it holds at most
 * at once and what was caught there. Pure (no Minecraft types) so it can be tested and saved as JSON.
 * <p>
 * {@link #peakFish} is the most distinct live fish (by UUID) seen inside the area in one sample, so walking away and
 * back or relogging never inflates it; {@link #fishUuids} (all distinct UUIDs ever seen) is for information only.
 * Species come only from catch messages (the fish entity does not say), keyed by species ("Sardine"); {@link #items}
 * keeps the full item name from the message ("Raw Sardine of Luck").
 */
final class PondData implements Pond {

    int id;
    String world;
    double minX, maxX, minY, maxY, minZ, maxZ;
    int peakFish;
    long lastSeen;
    final Set<String> fishUuids = new HashSet<>();
    /** Catches by species: sum of the counts in the messages. */
    final Map<String, Integer> species = new LinkedHashMap<>();
    /** Catches by full item name as printed ("Raw Sardine of Luck"). */
    final Map<String, Integer> items = new LinkedHashMap<>();
    /** Catch messages credited to this pond through a fish that was removed. */
    int catches;
    /** Catch messages with no removed fish, credited to the nearest pond. */
    int unmatched;

    long firstCatch, lastCatch;
    /** The water body this pond is (session-only, {@link WaterBodies.Body#id}); 0 = none known (distance rules apply). */
    transient long bodyId;
    /** Where a fish of this pond was last seen (inside the water), for matching the pond to a water body after loading. */
    double lastX, lastY, lastZ;

    boolean hasLast;
    /** The fish variant of this pond ({@link FishVariants#key}), null when no fish of it was read yet; a pond holds one variant only. */
    String variant;
    /** Fish by UUID to their variant, so a pond saved with mixed variants can be split on load. */
    final Map<String, String> fishVariants = new LinkedHashMap<>();

    /**
     * Where fish were actually seen (the area above can be a whole lake or sea, because it grows to the water body): the number of
     * sightings, the sum of their x / z (their mean is the pond's marker) and the box round them. Zero sightings = an old save.
     */
    int seenN;

    double seenSumX, seenSumZ, seenMinX, seenMaxX, seenMinZ, seenMaxZ;
    /** The widest the box of "where the fish were seen" is drawn (blocks), whatever the sightings spread to. */
    static final double SEEN_MAX = 96;
    /** The half-size of the box for a pond saved before sightings were kept (blocks). */
    static final double LEGACY_HALF = 12;

    PondData(int id, String world, double x, double y, double z) {
        this.id = id;
        this.world = world;
        minX = maxX = x;
        minY = maxY = y;
        minZ = maxZ = z;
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

    double centerX() {
        return bounds().centerX();
    }

    double centerY() {
        return bounds().centerY();
    }

    double centerZ() {
        return bounds().centerZ();
    }

    /**
     * Records a fish seen at the point; returns whether the marker ({@link #markerX}, {@link #markerZ}) moved enough to matter
     * to the map's index (more than 2 blocks), so the caller can bump its version.
     */
    boolean sight(double x, double z) {
        double ox = markerX(), oz = markerZ();
        if (seenN == 0) {
            seenMinX = seenMaxX = x;
            seenMinZ = seenMaxZ = z;
        } else {
            seenMinX = Math.min(seenMinX, x);
            seenMaxX = Math.max(seenMaxX, x);
            seenMinZ = Math.min(seenMinZ, z);
            seenMaxZ = Math.max(seenMaxZ, z);
        }
        seenN++;
        seenSumX += x;
        seenSumZ += z;
        return Math.hypot(markerX() - ox, markerZ() - oz) > 2;
    }

    /** The x of the pond's marker: the mean of where fish were seen, else where one was last seen, else the middle of the area. */
    @Override
    public double markerX() {
        return seenN > 0 ? seenSumX / seenN : hasLast ? lastX : centerX();
    }

    @Override
    public double markerZ() {
        return seenN > 0 ? seenSumZ / seenN : hasLast ? lastZ : centerZ();
    }

    /**
     * The box {@code {minX, minZ, maxX, maxZ}} the fish were seen in (what a hovered pond outlines): at most {@value #SEEN_MAX} blocks
     * a side round the marker and never outside the area; a pond with no sightings kept gets {@value #LEGACY_HALF} blocks round its
     * marker. Blocks, the max edge exclusive.
     */
    @Override
    public double[] seenBox() {
        double mx = markerX(), mz = markerZ(), h = SEEN_MAX / 2;
        double x0, x1, z0, z1;
        if (seenN > 0) {
            x0 = Math.max(seenMinX, mx - h);
            x1 = Math.min(seenMaxX + 1, mx + h);
            z0 = Math.max(seenMinZ, mz - h);
            z1 = Math.min(seenMaxZ + 1, mz + h);
        } else {
            x0 = Math.max(minX, mx - LEGACY_HALF);
            x1 = Math.min(maxX + 1, mx + LEGACY_HALF);
            z0 = Math.max(minZ, mz - LEGACY_HALF);
            z1 = Math.min(maxZ + 1, mz + LEGACY_HALF);
        }
        if (x1 <= x0) {
            x0 = mx - 1;
            x1 = mx + 1;
        }
        if (z1 <= z0) {
            z0 = mz - 1;
            z1 = mz + 1;
        }
        return new double[] {x0, z0, x1, z1};
    }

    /** Horizontal distance from the point to the area (0 inside). */
    double distance(double x, double z) {
        return bounds().distance(x, z);
    }

    /** Horizontal gap between the two areas (0 when they overlap). */
    double gap(PondData o) {
        return bounds().gap(o.bounds());
    }

    /** Whether the area is drawn on that map layer: always on the surface, on a band only when it overlaps the pond's heights, never on caves. */
    @Override
    public boolean visibleOn(String layer) {
        return bounds().visibleOn(layer);
    }

    /** Whether a fish of that variant may live in this pond: the pond has no variant yet, the fish has none read, or they are equal. */
    boolean accepts(String fishVariant) {
        return fishVariant == null || variant == null || variant.equals(fishVariant);
    }

    /** The DR fish species of the pond: the most caught species when it is one of the five ({@link FishVariants}; a catch confirms or overrides), else the variant's, else null. */
    @Override
    public String species() {
        String top = null;
        int n = 0;
        for (Map.Entry<String, Integer> e : species.entrySet()) {
            if (FishVariants.ofSpecies(e.getKey()) != null && e.getValue() > n) {
                n = e.getValue();
                top = e.getKey();
            }
        }
        if (top != null) return FishVariants.ofSpecies(top).species();
        FishVariants.Known k = FishVariants.of(variant);
        return k == null ? null : k.species();
    }

    /** The tier of the pond's species (a catch overrides the variant), 0 when unknown. */
    @Override
    public int tier() {
        FishVariants.Known k = FishVariants.ofSpecies(species());
        return k == null ? 0 : k.tier();
    }

    /** Grows the area to hold a water body's bounds (blocks, inclusive). */
    boolean extendTo(WaterBodies.Body b) {
        boolean c = extend(b.minX, b.minY, b.minZ);
        c |= extend(b.maxX + 1, b.maxY + 1, b.maxZ + 1);
        return c;
    }

    /** Vertical gap between the two areas (0 when they overlap). */
    double vGap(PondData o) {
        return bounds().vGap(o.bounds());
    }

    double vGap(double y) {
        return bounds().vGap(y);
    }

    /** Adds the other pond's data into this one (area, counts, catches). The peak is the larger of the two. */
    void absorb(PondData o) {
        extend(o.minX, o.minY, o.minZ);
        extend(o.maxX, o.maxY, o.maxZ);
        peakFish = Math.max(peakFish, o.peakFish);
        if (bodyId == 0) bodyId = o.bodyId;
        if (variant == null) variant = o.variant;
        o.fishVariants.forEach(fishVariants::putIfAbsent);
        if (o.hasLast && (!hasLast || o.lastSeen > lastSeen)) {
            lastX = o.lastX;
            lastY = o.lastY;
            lastZ = o.lastZ;
            hasLast = true;
        }
        lastSeen = Math.max(lastSeen, o.lastSeen);
        if (o.seenN > 0) {
            if (seenN == 0) {
                seenMinX = o.seenMinX;
                seenMaxX = o.seenMaxX;
                seenMinZ = o.seenMinZ;
                seenMaxZ = o.seenMaxZ;
            } else {
                seenMinX = Math.min(seenMinX, o.seenMinX);
                seenMaxX = Math.max(seenMaxX, o.seenMaxX);
                seenMinZ = Math.min(seenMinZ, o.seenMinZ);
                seenMaxZ = Math.max(seenMaxZ, o.seenMaxZ);
            }
            seenN += o.seenN;
            seenSumX += o.seenSumX;
            seenSumZ += o.seenSumZ;
        }
        fishUuids.addAll(o.fishUuids);
        o.species.forEach((k, v) -> species.merge(k, v, Integer::sum));
        o.items.forEach((k, v) -> items.merge(k, v, Integer::sum));
        catches += o.catches;
        unmatched += o.unmatched;
        if (o.firstCatch > 0 && (firstCatch == 0 || o.firstCatch < firstCatch)) firstCatch = o.firstCatch;
        lastCatch = Math.max(lastCatch, o.lastCatch);
    }

    void addCatch(CatchParser.Catch c, long now, boolean matched) {
        if (!matched) {
            unmatched++;
            return;
        }
        catches++;
        species.merge(c.species(), c.count(), Integer::sum);
        items.merge(c.item(), c.count(), Integer::sum);
        if (firstCatch == 0) firstCatch = now;
        lastCatch = now;
    }

    /** "Sardine ×14, Sardine of Luck ×4" (most caught first), or "" without catches. */
    @Override
    public String catchSummary() {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(items.entrySet());
        l.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : l) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(CatchParser.display(e.getKey())).append(" ×").append(e.getValue());
        }
        return sb.toString();
    }

    @Override
    public int peakFish() {
        return peakFish;
    }

    @Override
    public int catches() {
        return catches;
    }

    @Override
    public String variant() {
        return variant;
    }

    @Override
    public int unmatched() {
        return unmatched;
    }

    @Override
    public int id() {
        return id;
    }

    @Override
    public Map<String, Integer> catchesBySpecies() {
        return Collections.unmodifiableMap(species);
    }

    void setVariant(String v) {
        variant = v;
    }
}
