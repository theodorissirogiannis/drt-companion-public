package com.drtheory.companion.feature.map.vaultkeys;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.drtheory.companion.feature.map.obs.chests.api.ChestKeySource;
import com.drtheory.companion.feature.map.obs.chests.api.ChestKeys;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per vault statistics aggregated from the raw rows ({@link VaultKeyRows}), pure and recomputable. For each vault:
 * <ul>
 * <li><b>Reach</b>: how far from the vault a mob's <b>spawn</b> position may be for the mob to count. Until the vault has a key it is
 *     {@value #DEFAULT_REACH} blocks; with keys it is the largest spawn-to-vault distance of a mob that dropped one, plus {@value #REACH_PAD},
 *     never below the default and capped at {@value #MAX_REACH}.</li>
 * <li><b>Kills</b>: credited kills whose spawn position is within the reach; where reaches overlap, a kill counts for the nearest vault only.
 *     A kill that dropped a vault's key always counts for that vault, so keys never exceed kills.</li>
 * <li><b>Keys</b>: base keys (a mob's drop chance) and Key Find keys apart; keys with no kill in the attribution window are
 *     {@code unattributed} and stay out of the chance. <b>Observed chance</b> = base keys / kills.</li>
 * <li><b>Spawn points</b>: distinct spawn points (spawner / area / first-seen positions, merged within {@value #MERGE_POINTS} blocks) of the
 *     kills and spawn areas in reach: DR's "mobs around a chest" is most likely spawner slots. <b>Unique mobs</b>: distinct UUIDs of the kills
 *     and of the areas' seen mobs; it grows with every respawn, so it is kept as information and the count is the spawn points.</li>
 * </ul>
 * Distances are 3D between the spawn position and the vault block's coordinates. Pure.
 */
public final class VaultKeyStats {

    public static final double DEFAULT_REACH = 48,
            MAX_REACH = 64,
            REACH_PAD = 4,
            MERGE_POINTS = 6,
            MERGE_POINTS_Y = 8,
            SNAP_VAULT = 2.5;
    /** Below this many kills a vault's observed chance counts as unknown for the chance filter (the hover still shows it with its sample size). */
    public static final int MIN_KILLS = 10;

    public static final int FORMAT = 1;

    /** Version 1, the legacy {@code format} 1 written next to it. */
    public static final Schema SCHEMA = Schema.withLegacy(1, "format", FORMAT);

    /** A spawn area as the statistics see it: its centre and the UUIDs of the mobs seen in it. */
    public record Area(double x, double y, double z, Collection<String> uuids) {}

    public record Stat(
            int x,
            int y,
            int z,
            int kills,
            int keys,
            int keyFind,
            int unattributed,
            int mobs,
            int points,
            double reach,
            Map<String, Integer> droppers) {

        /** Observed chance (base keys / kills), 0 without kills. */
        public double chance() {
            return kills > 0 ? (double) keys / kills : 0;
        }

        /** The mob count the slider and the hover use: the spawn points. */
        public int count() {
            return points;
        }

        public boolean any() {
            return kills > 0 || keys > 0 || keyFind > 0 || unattributed > 0;
        }
    }

    public static double dist(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx, dy = ay - by, dz = az - bz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** One vault's accumulator. */
    private static final class Acc {
        final int[] pos;
        double reach = DEFAULT_REACH, maxDrop = -1;
        final Set<String> kills = new LinkedHashSet<>(), mobs = new LinkedHashSet<>();
        final List<double[]> points = new ArrayList<>();
        final Map<String, Integer> droppers = new HashMap<>();
        int keys, keyFind, unattributed;

        Acc(int[] pos) {
            this.pos = pos;
        }
    }

    /** Vaults bucketed in 32-block cells. */
    private static final class Grid {
        final Map<Long, List<Acc>> cells = new HashMap<>();

        static long key(int cx, int cz) {
            return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
        }

        void add(Acc a) {
            cells.computeIfAbsent(key(a.pos[0] >> 5, a.pos[2] >> 5), k -> new ArrayList<>())
                    .add(a);
        }

        List<Acc> near(double x, double z, double r) {
            List<Acc> out = new ArrayList<>();
            for (int cx = (int) Math.floor(x - r) >> 5; cx <= (int) Math.floor(x + r) >> 5; cx++)
                for (int cz = (int) Math.floor(z - r) >> 5; cz <= (int) Math.floor(z + r) >> 5; cz++) {
                    List<Acc> l = cells.get(key(cx, cz));
                    if (l != null) out.addAll(l);
                }
            return out;
        }
    }

    private static int cmpPos(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        return 0;
    }

    /** The vault a spawn position belongs to: the nearest whose reach holds it (ties: the lowest x, y, z), or null. */
    private static Acc owner(Grid g, double x, double y, double z) {
        Acc best = null;
        double bd = Double.MAX_VALUE;
        for (Acc a : g.near(x, z, MAX_REACH)) {
            double d = dist(x, y, z, a.pos[0], a.pos[1], a.pos[2]);
            if (d > a.reach) continue;
            if (d < bd || d == bd && cmpPos(a.pos, best.pos) < 0) {
                bd = d;
                best = a;
            }
        }
        return best;
    }

    /** The statistics of every vault with any data. {@code vaults} are the known vault blocks ({@code {x, y, z}}); a key's vault that is not among them is added. */
    public static List<Stat> compute(
            Collection<int[]> vaults,
            Collection<VaultKeyRows.Kill> killRows,
            Collection<VaultKeyRows.Key> keyRows,
            Collection<Area> areas) {
        Map<String, VaultKeyRows.Kill> kills = new LinkedHashMap<>();
        for (VaultKeyRows.Kill k : killRows) kills.putIfAbsent(k.key(), k);
        Map<String, VaultKeyRows.Key> keys = new LinkedHashMap<>();
        List<VaultKeyRows.Key> byTime = new ArrayList<>(keyRows);
        byTime.sort(Comparator.comparingLong(VaultKeyRows.Key::t));
        Map<String, Long> lastKey = new HashMap<>();
        for (VaultKeyRows.Key k : byTime) { // one message recorded twice (live and replayed, a few ms apart) is one key
            String v = k.vx() + "," + k.vy() + "," + k.vz();
            Long prev = lastKey.get(v);
            if (prev != null && k.t() - prev < VaultKeyAttribution.DEDUPE_MS) continue;
            lastKey.put(v, k.t());
            keys.putIfAbsent(k.key(), k);
        }

        Map<Long, Acc> byPos = new HashMap<>();
        Grid grid = new Grid();
        List<int[]> sorted = new ArrayList<>(vaults);
        sorted.sort(VaultKeyStats::cmpPos);
        for (int[] v : sorted) addVault(byPos, grid, v[0], v[1], v[2]);

        Map<String, Acc> keyVault = new HashMap<>();
        for (VaultKeyRows.Key k : keys.values()) {
            Acc best = null;
            double bd = SNAP_VAULT;
            for (Acc a : grid.near(k.vx(), k.vz(), SNAP_VAULT)) {
                double d = dist(k.vx(), k.vy(), k.vz(), a.pos[0], a.pos[1], a.pos[2]);
                if (d <= bd && (best == null || d < bd || cmpPos(a.pos, best.pos) < 0)) {
                    bd = d;
                    best = a;
                }
            }
            if (best == null) best = addVault(byPos, grid, k.vx(), k.vy(), k.vz());
            keyVault.put(k.key(), best);
            if (!k.keyFind() && k.uuid() != null) {
                best.maxDrop =
                        Math.max(best.maxDrop, dist(k.sx(), k.sy(), k.sz(), best.pos[0], best.pos[1], best.pos[2]));
            }
        }
        for (Acc a : byPos.values())
            if (a.maxDrop >= 0) a.reach = Math.min(MAX_REACH, Math.max(DEFAULT_REACH, a.maxDrop + REACH_PAD));

        for (VaultKeyRows.Kill k : kills.values()) {
            Acc a = owner(grid, k.sx(), k.sy(), k.sz());
            if (a != null) addKill(a, k.uuid(), k.sx(), k.sy(), k.sz(), k.src());
        }
        for (VaultKeyRows.Key k : keys.values()) {
            Acc a = keyVault.get(k.key());
            if (k.keyFind()) a.keyFind++;
            else if (k.uuid() == null) a.unattributed++;
            else {
                a.keys++;
                a.droppers.merge(k.name() == null || k.name().isEmpty() ? "?" : k.name(), 1, Integer::sum);
                addKill(
                        a, k.uuid(), k.sx(), k.sy(), k.sz(),
                        k.src()); // the killer of a key is one of the vault's kills even if another vault is nearer
            }
        }
        for (Area ar : areas) {
            Acc a = owner(grid, ar.x(), ar.y(), ar.z());
            if (a == null) continue;
            a.mobs.addAll(ar.uuids());
            a.points.add(new double[] {ar.x(), ar.y(), ar.z()});
        }

        List<Stat> out = new ArrayList<>();
        for (Acc a : byPos.values()) {
            Stat s = new Stat(
                    a.pos[0],
                    a.pos[1],
                    a.pos[2],
                    a.kills.size(),
                    a.keys,
                    a.keyFind,
                    a.unattributed,
                    a.mobs.size(),
                    clusters(a.points),
                    a.reach,
                    sortedDroppers(a.droppers));
            if (s.any()) out.add(s);
        }
        out.sort((p, q) -> cmpPos(new int[] {p.x(), p.y(), p.z()}, new int[] {q.x(), q.y(), q.z()}));
        return out;
    }

    private static Acc addVault(Map<Long, Acc> byPos, Grid grid, int x, int y, int z) {
        return byPos.computeIfAbsent(ChestKeys.pack(x, y, z), k -> {
            Acc a = new Acc(new int[] {x, y, z});
            grid.add(a);
            return a;
        });
    }

    private static void addKill(Acc a, String uuid, double x, double y, double z, String src) {
        a.mobs.add(uuid);
        if (!a.kills.add(uuid)) return;
        if (src != null && !VaultKeyRows.DEATH.equals(src)) a.points.add(new double[] {x, y, z});
    }

    private static Map<String, Integer> sortedDroppers(Map<String, Integer> m) {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : l) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Distinct spawn points: the positions sorted by x, z, y, each merged into the first earlier one within {@value #MERGE_POINTS} blocks (and {@value #MERGE_POINTS_Y} vertically). */
    static int clusters(List<double[]> pts) {
        List<double[]> p = new ArrayList<>(pts);
        p.sort(Comparator.<double[]>comparingDouble(a -> a[0])
                .thenComparingDouble(a -> a[2])
                .thenComparingDouble(a -> a[1]));
        List<double[]> kept = new ArrayList<>();
        for (double[] q : p) {
            boolean merged = false;
            for (double[] k : kept) {
                if (Math.hypot(q[0] - k[0], q[2] - k[2]) <= MERGE_POINTS && Math.abs(q[1] - k[1]) <= MERGE_POINTS_Y) {
                    merged = true;
                    break;
                }
            }
            if (!merged) kept.add(q);
        }
        return kept.size();
    }

    // ------------------------------------------------------------------ summary file and pack merge

    /** {@code vault_keys.json}: the compact summary of a world, rebuilt from the jsonl on load and carried by shared packs. */
    public static String toJson(String world, List<Stat> stats) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", world);
        o.addProperty("minKills", MIN_KILLS);
        JsonArray arr = new JsonArray();
        for (Stat s : stats) {
            JsonObject j = new JsonObject();
            j.addProperty("x", s.x());
            j.addProperty("y", s.y());
            j.addProperty("z", s.z());
            j.addProperty("kills", s.kills());
            j.addProperty("keys", s.keys());
            if (s.keyFind() > 0) j.addProperty("keyFind", s.keyFind());
            if (s.unattributed() > 0) j.addProperty("unattributed", s.unattributed());
            j.addProperty("mobs", s.mobs());
            j.addProperty("points", s.points());
            j.addProperty("reach", s.reach());
            if (!s.droppers().isEmpty()) {
                JsonObject d = new JsonObject();
                s.droppers().forEach(d::addProperty);
                j.add("droppers", d);
            }
            arr.add(j);
        }
        o.add("vaults", arr);
        return Gsons.PRETTY.toJson(o);
    }

    /** Reads a summary; damaged text gives an empty list. */
    public static List<Stat> fromJson(String json) {
        List<Stat> out = new ArrayList<>();
        try {
            for (JsonElement e : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("vaults")) {
                try {
                    JsonObject j = e.getAsJsonObject();
                    Map<String, Integer> d = new LinkedHashMap<>();
                    if (j.has("droppers"))
                        for (Map.Entry<String, JsonElement> en :
                                j.getAsJsonObject("droppers").entrySet())
                            d.put(en.getKey(), en.getValue().getAsInt());
                    out.add(new Stat(
                            j.get("x").getAsInt(),
                            j.get("y").getAsInt(),
                            j.get("z").getAsInt(),
                            ObsFiles.num(j, "kills"),
                            ObsFiles.num(j, "keys"),
                            ObsFiles.num(j, "keyFind"),
                            ObsFiles.num(j, "unattributed"),
                            ObsFiles.num(j, "mobs"),
                            ObsFiles.num(j, "points"),
                            j.has("reach") ? j.get("reach").getAsDouble() : DEFAULT_REACH,
                            d));
                } catch (RuntimeException err) {
                    Failures.skipped("VaultKeyStats.fromJson", err);
                    // a bad row is skipped
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("VaultKeyStats.fromJson#2", err);
            // empty
        }
        return out;
    }

    /**
     * What a pack adds under the player's own statistics: per vault the richer sample (more kills) wins, so a pack fills gaps and importing the
     * same data again changes nothing (summing would count it twice).
     */
    public static List<Stat> mergeUnder(List<Stat> own, List<Stat> pack) {
        Map<Long, Stat> m = new LinkedHashMap<>();
        for (Stat s : pack) m.put(ChestKeys.pack(s.x(), s.y(), s.z()), s);
        for (Stat s : own) m.merge(ChestKeys.pack(s.x(), s.y(), s.z()), s, (p, o) -> o.kills() >= p.kills() ? o : p);
        List<Stat> out = new ArrayList<>(m.values());
        out.sort((p, q) -> cmpPos(new int[] {p.x(), p.y(), p.z()}, new int[] {q.x(), q.y(), q.z()}));
        return out;
    }

    // ------------------------------------------------------------------ the ChestKeySource

    /** The key data the UI reads: swapped whole when the statistics are recomputed. */
    public static final class Source implements ChestKeySource {

        private volatile Map<String, Map<Long, Stat>> data = Map.of();

        public synchronized void set(String world, List<Stat> stats) {
            Map<String, Map<Long, Stat>> n = new HashMap<>(data);
            Map<Long, Stat> m = new HashMap<>();
            for (Stat s : stats) m.put(ChestKeys.pack(s.x(), s.y(), s.z()), s);
            n.put(world, m);
            data = n;
        }

        @Override
        public boolean hasData(String world) {
            Map<Long, Stat> m = data.get(world);
            return ChestKeys.appliesTo(world) && m != null && !m.isEmpty();
        }

        @Override
        public ChestKeys.Key find(String world, int x, int y, int z) {
            Map<Long, Stat> m = ChestKeys.appliesTo(world) ? data.get(world) : null;
            Stat s = m == null ? null : m.get(ChestKeys.pack(x, y, z));
            return s == null ? null : toKey(s);
        }
    }

    static ChestKeys.Key toKey(Stat s) {
        return new ChestKeys.Key(
                s.count(),
                s.chance(),
                s.kills(),
                s.keys(),
                s.keyFind(),
                new ArrayList<>(s.droppers().keySet()));
    }

    /** The source {@link VaultKeyObserver} installs as {@link ChestKeys#setSource}. */
    public static final Source SOURCE = new Source();

    private VaultKeyStats() {}
}
