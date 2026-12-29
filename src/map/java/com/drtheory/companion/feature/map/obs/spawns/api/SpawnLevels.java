package com.drtheory.companion.feature.map.obs.spawns.api;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The level spread of an observed spawn area, from the server's spawner list that ships with the mod
 * ({@code assets/drtcompanion/map/spawn_levels.json}: {@code {"version":2,"types":[...],"names":[...],"rows":[[x,y,z,level,elite,type,name],...]}},
 * made by {@code scripts/map/gen_spawn_levels.py}); it is never written into a player's files. It covers the overworld, which Andalucia and Avalon
 * City share ({@link #appliesTo}); the dungeons are not in it (each is one fixed level).
 * <ul>
 * <li>Candidates: the rows of the same elite kind inside the area's box grown by {@value #NEAR} blocks and {@value #NEAR_Y} vertically (the
 *     overworld stacks surface and cave spawners over the same x, z, and an observed box can be 150 blocks wide).</li>
 * <li>Name match: of those, the rows of the same mob: the row's {@code mob_type} ("tripoli") inside one of the area's mob names ("Tripoli
 *     Lieutenant"), else the row's family name inside one (or the other way round). Letters only, case ignored. With none, the candidates
 *     of the area's own tier (its name colour), or all of them when the tier is unknown.</li>
 * <li>Tiers: the rows' levels are grouped by tier ({@link #tierOf}); a range never crosses a tier. Each row spreads {@value #MOB_SPREAD} level
 *     either way for a normal mob and not at all for an elite (observed: an elite is exactly its spawner's level). An area with name-matched
 *     rows in two tiers (an overground and an underground spawner) has two ranges.</li>
 * <li>Observed levels widen the range of their tier (or add one). No row and no observed level: unknown (an empty list).</li>
 * </ul>
 * "Else the nearest row within {@value #NEAR} blocks of the centre" needs no code: that disc lies inside the grown box. Pure (no Minecraft types).
 */
public final class SpawnLevels {

    public static final String RESOURCE = "/assets/drtcompanion/map/spawn_levels.json";
    public static final int NEAR = 8, NEAR_Y = 16, MOB_SPREAD = 1;
    /** The lowest and highest level of the data (the level sliders' range). */
    public static final int MIN_LEVEL = 1, MAX_LEVEL = 105;

    private static final int CELL_SHIFT = 4;

    /** A level range, {@code lo <= hi}. */
    public record Range(int lo, int hi) {
        /** "Lv 89" for one level, "Lv 47–49" otherwise. */
        public String label() {
            return "Lv " + (lo == hi ? Integer.toString(lo) : lo + "–" + hi);
        }

        /** Whether this range shares a level with {@code a .. b}. */
        public boolean overlaps(int a, int b) {
            return lo <= b && hi >= a;
        }
    }

    /** The range of one tier. */
    public record Tiered(int tier, Range range) {
        public String label() {
            return "T" + tier + "  ·  " + range.label();
        }
    }

    /** Whether any of the ranges shares a level with {@code a .. b}. */
    public static boolean overlaps(List<Tiered> ranges, int a, int b) {
        for (Tiered t : ranges) if (t.range().overlaps(a, b)) return true;
        return false;
    }

    /** The tiers' ranges merged by tier (lowest lo, highest hi), ascending; for a group of areas. */
    public static List<Tiered> merge(Iterable<List<Tiered>> all) {
        TreeMap<Integer, int[]> m = new TreeMap<>();
        for (List<Tiered> l : all)
            for (Tiered t : l)
                m.merge(t.tier(), new int[] {t.range().lo(), t.range().hi()}, (p, q) ->
                        new int[] {Math.min(p[0], q[0]), Math.max(p[1], q[1])});
        List<Tiered> out = new ArrayList<>();
        for (Map.Entry<Integer, int[]> e : m.entrySet())
            out.add(new Tiered(e.getKey(), new Range(e.getValue()[0], e.getValue()[1])));
        return out;
    }

    private record Row(double x, double y, double z, int level, String type, String name) {}

    /** Letters only, lower case: "Tripoli Lieutenant" and "tripoli_lieutenant" compare equal. */
    static String norm(String s) {
        StringBuilder b = new StringBuilder();
        if (s != null)
            for (int i = 0; i < s.length(); i++)
                if (Character.isLetter(s.charAt(i))) b.append(Character.toLowerCase(s.charAt(i)));
        return b.toString();
    }

    /** The rows of one world and kind, bucketed in 16-block cells. */
    private static final class Grid {
        final Map<Long, List<Row>> cells = new HashMap<>();

        static long key(int cx, int cz) {
            return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
        }

        void add(Row r) {
            cells.computeIfAbsent(
                            key((int) Math.floor(r.x) >> CELL_SHIFT, (int) Math.floor(r.z) >> CELL_SHIFT),
                            k -> new ArrayList<>())
                    .add(r);
        }

        /** The rows with x in minX..maxX and z in minZ..maxZ. */
        List<Row> in(double minX, double minZ, double maxX, double maxZ) {
            List<Row> out = new ArrayList<>();
            int x0 = (int) Math.floor(minX) >> CELL_SHIFT, x1 = (int) Math.floor(maxX) >> CELL_SHIFT;
            int z0 = (int) Math.floor(minZ) >> CELL_SHIFT, z1 = (int) Math.floor(maxZ) >> CELL_SHIFT;
            for (int cx = x0; cx <= x1; cx++)
                for (int cz = z0; cz <= z1; cz++) {
                    List<Row> l = cells.get(key(cx, cz));
                    if (l == null) continue;
                    for (Row r : l) if (r.x >= minX && r.x <= maxX && r.z >= minZ && r.z <= maxZ) out.add(r);
                }
            return out;
        }
    }

    /** The normal spawners' rows and the elites'. */
    private final Grid normal, elites;

    private SpawnLevels(Grid normal, Grid elites) {
        this.normal = normal;
        this.elites = elites;
    }

    /** Whether the data covers the map world (the overworld's two worlds). */
    public static boolean appliesTo(String world) {
        return MapWorld.ANDALUCIA.equals(world) || MapWorld.AVALON.equals(world) || MapWorld.WEFERI.equals(world);
    }

    /** Reads the data's JSON; a damaged or unexpected file gives an empty set. */
    public static SpawnLevels parse(String json) {
        Grid normal = new Grid(), elites = new Grid();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            List<String> types = table(o, "types"), names = table(o, "names");
            for (JsonElement e : o.getAsJsonArray("rows")) {
                try {
                    JsonArray a = e.getAsJsonArray();
                    String type = pick(types, a, 5), name = pick(names, a, 6);
                    (a.get(4).getAsInt() != 0 ? elites : normal)
                            .add(new Row(
                                    a.get(0).getAsInt(),
                                    a.get(1).getAsInt(),
                                    a.get(2).getAsInt(),
                                    a.get(3).getAsInt(),
                                    type,
                                    name));
                } catch (RuntimeException err) {
                    Failures.skipped("SpawnLevels.parse", err);
                    // a bad row is skipped
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("SpawnLevels.parse#2", err);
            // empty
        }
        return new SpawnLevels(normal, elites);
    }

    private static List<String> table(JsonObject o, String key) {
        List<String> l = new ArrayList<>();
        if (o.has(key)) for (JsonElement e : o.getAsJsonArray(key)) l.add(norm(e.getAsString()));
        return l;
    }

    /** The table entry a row points at ({@code a[i]}); "" when the row has none. */
    private static String pick(List<String> table, JsonArray a, int i) {
        if (a.size() <= i) return "";
        int k = a.get(i).getAsInt();
        return k >= 0 && k < table.size() ? table.get(k) : "";
    }

    private static volatile SpawnLevels bundled;

    /** The bundled data (read once). */
    public static SpawnLevels bundled() {
        SpawnLevels b = bundled;
        if (b == null) {
            bundled = b = parse(BundledJson.text(RESOURCE, "{}"));
        }
        return b;
    }

    /**
     * The level ranges of a spawn area of that kind, tier and box, one per tier, ascending (empty: unknown). {@code names} are the mob names
     * seen (and the base name) and {@code observed} the levels seen; see the class comment. A world the data does not cover (a dungeon) has
     * only the observed levels.
     */
    public List<Tiered> ofArea(
            String world,
            boolean elite,
            int areaTier,
            Collection<String> names,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ,
            Collection<Integer> observed) {
        TreeMap<Integer, int[]> byTier = new TreeMap<>();
        if (appliesTo(world)) {
            List<Row> cand = new ArrayList<>();
            for (Row r : (elite ? elites : normal).in(minX - NEAR, minZ - NEAR, maxX + NEAR, maxZ + NEAR))
                if (r.y >= minY - NEAR_Y && r.y <= maxY + NEAR_Y) cand.add(r);
            List<Row> use = matching(cand, names);
            if (use.isEmpty())
                for (Row r : cand) if (areaTier <= 0 || Tier.fromLevel(r.level).number() == areaTier) use.add(r);
            int s = elite ? 0 : MOB_SPREAD;
            for (Row r : use) widen(byTier, Tier.fromLevel(r.level).number(), r.level - s, r.level + s);
        }
        for (int l : observed) if (l > 0) widen(byTier, Tier.fromLevel(l).number(), l, l);
        List<Tiered> out = new ArrayList<>();
        for (Map.Entry<Integer, int[]> e : byTier.entrySet())
            out.add(new Tiered(
                    e.getKey(), new Range(Math.max(MIN_LEVEL, e.getValue()[0]), Math.max(MIN_LEVEL, e.getValue()[1]))));
        return out;
    }

    private static void widen(Map<Integer, int[]> m, int tier, int lo, int hi) {
        m.merge(tier, new int[] {lo, hi}, (p, q) -> new int[] {Math.min(p[0], q[0]), Math.max(p[1], q[1])});
    }

    /** The candidates of the same mob as the area's names: by the row's mob type first, else by its family name. */
    private static List<Row> matching(List<Row> cand, Collection<String> names) {
        List<String> ns = new ArrayList<>();
        for (String n : names) {
            String k = norm(n);
            if (!k.isEmpty()) ns.add(k);
        }
        List<Row> byType = new ArrayList<>(), byName = new ArrayList<>();
        for (Row r : cand) {
            for (String n : ns) {
                if (!r.type.isEmpty() && n.contains(r.type)) {
                    byType.add(r);
                    break;
                }
            }
            for (String n : ns) {
                if (!r.name.isEmpty() && (n.contains(r.name) || (n.length() >= 4 && r.name.contains(n)))) {
                    byName.add(r);
                    break;
                }
            }
        }
        return !byType.isEmpty() ? byType : byName;
    }

    /** As above for an observed area: its mob names, tier and levels histogram. */
    public List<Tiered> ofArea(String world, SpawnArea a) {
        List<String> names = new ArrayList<>(a.names().keySet());
        names.add(a.base());
        return ofArea(
                world,
                a.elite(),
                a.tier(),
                names,
                a.minX(),
                a.minY(),
                a.minZ(),
                a.maxX(),
                a.maxY(),
                a.maxZ(),
                a.levels().keySet());
    }

    /** The nearest bundled spawner of the mob within {@code maxXz} blocks (and {@code maxY} vertically), as {@code {x, y, z}}, or null. Same-kind (elite or not) spawners win over the other kind. */
    public double[] nearestSpawner(
            String world, String mobName, boolean elite, double x, double y, double z, double maxXz, double maxY) {
        if (!appliesTo(world)) return null;
        String n = norm(mobName);
        if (n.isEmpty()) return null;
        double[] best = null;
        double bd = Double.MAX_VALUE;
        for (int pass = 0; pass < 2 && best == null; pass++) {
            for (Row r : ((pass == 0) == elite ? elites : normal).in(x - maxXz, z - maxXz, x + maxXz, z + maxXz)) {
                if (!((!r.name.isEmpty() && n.contains(r.name)) || (!r.type.isEmpty() && n.contains(r.type)))) continue;
                double d = Math.hypot(r.x - x, r.z - z);
                if (d > maxXz || Math.abs(r.y - y) > maxY || d >= bd) continue;
                bd = d;
                best = new double[] {r.x, r.y, r.z};
            }
        }
        return best;
    }

    /** The level of a named elite shown at a point (a wiki / website marker or a seen spawn point): the elite rows within {@value #NEAR} blocks (and {@value #NEAR_Y} vertically), else null; a NaN {@code y} (not known) ignores the height. */
    public Range ofElitePoint(String world, double x, double y, double z) {
        if (!appliesTo(world)) return null;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (Row r : elites.in(x - NEAR, z - NEAR, x + NEAR, z + NEAR)) {
            if (Math.hypot(r.x - x, r.z - z) > NEAR || Math.abs(r.y - y) > NEAR_Y) continue;
            lo = Math.min(lo, r.level);
            hi = Math.max(hi, r.level);
        }
        return lo > hi ? null : new Range(lo, hi);
    }
}
