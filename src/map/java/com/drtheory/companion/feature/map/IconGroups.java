package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Zoom-based grouping of point-like map items (spawn areas, chests, ore veins ...) so a zoomed-out map draws a few icons
 * with a count instead of thousands. Pure (no Minecraft types).
 * <ul>
 * <li>Groups are made in <b>world space</b> on power-of-two grids ({@link #cell}: level 3 = 8 blocks ... level 11 = 2048), so
 *     they do not change while the map is panned (screen-space cells flicker), and the grids nest: a coarser level only
 *     merges finer groups. Items of one {@code kind} in one cell form one {@link Group}, placed at the members' centroid.</li>
 * <li>{@link #levelFor} picks the level whose cell is about {@value #TARGET_PX} screen pixels for the zoom; from
 *     {@value #OFF_ZOOM} px per block on grouping is off ({@code -1}: every item is drawn alone).</li>
 * <li>Items of different {@link Spec#region zones} (atlas named regions) never share a group, whatever the level: the region is
 *     part of the group key next to the kind, so the coarsest level is one group per kind per zone.</li>
 * <li>Each level is built once, lazily, and is kept with the items (the caller keeps one {@code IconGroups} per data
 *     version and filter state), so a frame costs O(visible groups): one {@link SpatialIndex} query and a sort of what it returns.</li>
 * <li>A group's {@code lead} is a member of the icon most members share (ties: the higher tier); its {@code tier} is the highest tier of the members;
 *     it is "pending" when any member is.</li>
 * </ul>
 */
public final class IconGroups<T> {

    public static final int MIN_LEVEL = 3, MAX_LEVEL = 11;
    public static final double TARGET_PX = 40, OFF_ZOOM = 4;

    /** What the grouping needs to know about an item. */
    public interface Spec<T> {
        /** Items of one kind may group; other kinds never do (a chest type, a mob head, an ore). */
        String kind(T t);

        /** Which picture the item draws (members sharing the most common picture name the group's icon). */
        String icon(T t);

        /** What the item is called in a tooltip breakdown ("Bandit T2"). */
        String label(T t);

        double x(T t);

        double z(T t);

        int tier(T t);

        boolean pending(T t);

        /**
         * The zone the item lies in (an atlas named region, else its major region, else "-"): items of different zones never
         * group, at any level. "" (the default) means no zones, today's behaviour. Called once per item and grouping.
         */
        default String region(T t) {
            return "";
        }
    }

    /** Items of one kind in one cell of one level. */
    public static final class Group<T> {
        public final int level, seq;
        public final String kind, region;
        public final List<T> members = new ArrayList<>();
        public double x,
                z,
                minX = Double.MAX_VALUE,
                minZ = Double.MAX_VALUE,
                maxX = -Double.MAX_VALUE,
                maxZ = -Double.MAX_VALUE;
        public int tier, pendingCount;
        public T lead;
        private final Map<String, int[]> byLabel = new LinkedHashMap<>();

        Group(int level, int seq, String kind, String region) {
            this.level = level;
            this.seq = seq;
            this.kind = kind;
            this.region = region;
        }

        public int count() {
            return members.size();
        }

        public boolean pending() {
            return pendingCount > 0;
        }

        /** The members by label, most first (ties by label), at most {@code max} rows. */
        public List<Map.Entry<String, Integer>> breakdown(int max) {
            List<Map.Entry<String, Integer>> l = new ArrayList<>();
            byLabel.forEach((k, v) -> l.add(Map.entry(k, v[0])));
            l.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                    .reversed()
                    .thenComparing(Map.Entry::getKey));
            return l.size() > max ? l.subList(0, max) : l;
        }
    }

    private record Key(long cell, String kind, String region) {}

    private final Spec<T> spec;
    private final List<T> items;
    private final Map<Integer, SpatialIndex<Group<T>>> indexes = new HashMap<>();
    /** The zone of each item, computed once at the first level built (the assignment is kept for the life of this grouping). */
    private String[] zones;
    /** Levels built so far (tests, perf). */
    int builds;

    public IconGroups(List<T> items, Spec<T> spec) {
        this.items = items;
        this.spec = spec;
    }

    /** The grouping level for a zoom (px per block), or -1 when grouping is off. */
    public static int levelFor(double zoom) {
        if (zoom >= OFF_ZOOM || zoom <= 0) return -1;
        int l = (int) Math.round(Math.log(TARGET_PX / zoom) / Math.log(2));
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, l));
    }

    public static int cell(int level) {
        return 1 << level;
    }

    private static long cellKey(double x, double z, int level) {
        long cx = (long) Math.floor(x / cell(level)), cz = (long) Math.floor(z / cell(level));
        return (cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private SpatialIndex<Group<T>> index(int level) {
        SpatialIndex<Group<T>> idx = indexes.get(level);
        if (idx != null) return idx;
        long perfT = Perf.start();
        Map<Key, Group<T>> groups = new LinkedHashMap<>();
        Map<Group<T>, Map<String, int[]>> icons = new HashMap<>();
        if (zones == null) {
            zones = new String[items.size()];
            for (int i = 0; i < zones.length; i++) zones[i] = spec.region(items.get(i));
        }
        int at = 0;
        for (T t : items) {
            double x = spec.x(t), z = spec.z(t);
            Group<T> g = groups.computeIfAbsent(
                    new Key(cellKey(x, z, level), spec.kind(t), zones[at++]),
                    k -> new Group<>(level, groups.size(), k.kind, k.region));
            g.members.add(t);
            g.x += x;
            g.z += z;
            g.minX = Math.min(g.minX, x);
            g.maxX = Math.max(g.maxX, x);
            g.minZ = Math.min(g.minZ, z);
            g.maxZ = Math.max(g.maxZ, z);
            int tier = spec.tier(t);
            g.tier = Math.max(g.tier, tier);
            if (spec.pending(t)) g.pendingCount++;
            g.byLabel.computeIfAbsent(spec.label(t), k -> new int[1])[0]++;
            // icon tallies: count and best tier per picture
            int[] c = icons.computeIfAbsent(g, k -> new LinkedHashMap<>())
                    .computeIfAbsent(spec.icon(t), k -> new int[] {0, -1});
            c[0]++;
        }
        idx = new SpatialIndex<>();
        for (Group<T> g : groups.values()) {
            int n = g.members.size();
            g.x /= n;
            g.z /= n;
            g.lead = lead(g, icons.get(g));
            idx.add(g, (int) Math.floor(g.x), (int) Math.floor(g.z));
        }
        indexes.put(level, idx);
        builds++;
        Perf.end(MapPerfKeys.GROUP_BUILD, perfT);
        return idx;
    }

    /** A member of the most common picture, the highest tier of those (ties: the first). */
    private T lead(Group<T> g, Map<String, int[]> icons) {
        String best = null;
        int bn = 0, bt = -1;
        for (T t : g.members) {
            String ic = spec.icon(t);
            int n = icons.get(ic)[0];
            // the winning picture: most members; ties the picture holding the higher tier
            int pictureTier = 0;
            for (T u : g.members) if (spec.icon(u).equals(ic)) pictureTier = Math.max(pictureTier, spec.tier(u));
            if (n > bn || n == bn && pictureTier > bt) {
                best = ic;
                bn = n;
                bt = pictureTier;
            }
        }
        T lead = null;
        int lt = -1;
        for (T t : g.members)
            if (spec.icon(t).equals(best) && spec.tier(t) > lt) {
                lead = t;
                lt = spec.tier(t);
            }
        return lead;
    }

    /** The groups of the level whose centroid is in the rectangle (inclusive), in creation order. */
    public List<Group<T>> visible(int level, double x0, double z0, double x1, double z1) {
        List<Group<T>> out = new ArrayList<>();
        Consumer<Group<T>> add = out::add;
        index(level).query(x0, z0, x1, z1, add);
        out.sort(Comparator.comparingInt(g -> g.seq));
        return out;
    }

    /**
     * The coarsest level below the group's own at which its members no longer share one cell (so zooming to it splits the
     * group), or -1 when they stay together down to {@value #MIN_LEVEL}, where only the ungrouped zoom separates them.
     */
    public int splitLevel(Group<T> g) {
        for (int l = g.level - 1; l >= MIN_LEVEL; l--) {
            long first = -1;
            boolean same = true;
            for (T t : g.members) {
                long k = cellKey(spec.x(t), spec.z(t), l);
                if (first == -1) first = k;
                else if (k != first) {
                    same = false;
                    break;
                }
            }
            if (!same) return l;
        }
        return -1;
    }

    /** The smallest zoom of {@code zooms} (ascending) that is above {@code current} and splits a group whose {@link #splitLevel} is {@code split}. */
    public static double zoomToSplit(double[] zooms, double current, int split) {
        for (double z : zooms) {
            if (z <= current) continue;
            int l = levelFor(z);
            if (l == -1 || split != -1 && l <= split) return z;
        }
        return zooms[zooms.length - 1];
    }
}
