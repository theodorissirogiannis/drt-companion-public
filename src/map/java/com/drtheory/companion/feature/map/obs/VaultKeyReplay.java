package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.CaptureRows;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.JsonlWriter;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The one-off replay of the logs already on disk into {@code vault_keys.jsonl}: {@code runs/*}{@code /} and {@code outside-runs/*}{@code /}
 * {@code chat.jsonl} (unlock and Key Find lines) and {@code kills.jsonl}, with the spawn positions of the killed mobs from
 * {@code map/observations/<world>/spawns.jsonl} ({@code spawn_seen}), {@code spawns.json} (the areas' UUIDs) and the debug logs'
 * {@code entities.jsonl} ({@code entity_seen}); the earliest sighting of a UUID is its first-seen point ({@link SpawnPosition}).
 * Idempotent: rows already in the file (same kill {@code t}/UUID, same key {@code t}/vault) are not written again, and a marker file
 * ({@value #MARKER}, holding the result) stops {@link VaultKeyObserver} from running it twice. Off the render thread; needs no Minecraft.
 * The world of a kill or key is decided by its position ({@link MapWorld#contains}); a kill in a dungeon (its own dimension is not logged)
 * only counts if its coordinates fall near an overworld vault.
 */
public final class VaultKeyReplay {

    public static final String MARKER = "vault_keys.replay.done";
    private static final Pattern UNLOCK =
            Pattern.compile("^The key unlocks a nearby vault at (-?\\d+), (-?\\d+), (-?\\d+)!$");
    private static final String KEY_FIND = "Your Key Find resulted in a vault key.";
    private static final String[] WORLDS = {MapWorld.ANDALUCIA, MapWorld.AVALON, MapWorld.WEFERI};

    /** What the replay found, over everything now in the files (not only the rows it added). */
    public record Result(
            int addedKills,
            int addedKeys,
            int kills,
            int keys,
            int keyFindKeys,
            int unattributedKeys,
            int vaultsWithData,
            int vaultsWithKeys,
            Map<String, Integer> sources) {

        public String text() {
            return "added " + addedKills + " kills and " + addedKeys + " keys; now " + kills + " kills, " + keys
                    + " base keys, " + keyFindKeys + " Key Find keys, " + unattributedKeys
                    + " unattributed; vaults with data " + vaultsWithData + ", with keys " + vaultsWithKeys
                    + "; spawn positions " + sources;
        }
    }

    private record Ev(long t, int order, JsonObject kill, int vx, int vy, int vz) {}

    private record First(long t, double x, double y, double z, int areaId) {}

    static String world(double x, double z) {
        return MapWorld.inWeferiBox(x, z)
                ? MapWorld.WEFERI
                : MapWorld.inAvalonBox(x, z) ? MapWorld.AVALON : MapWorld.ANDALUCIA;
    }

    /** Replays the logs under {@code base} ({@code drt-companion/}); {@code writeMarker} stops later runs. */
    public static Result run(File base, SpawnLevels levels, boolean writeMarker) throws IOException {
        List<File> dirs = new ArrayList<>();
        for (String d : new String[] {"runs", "outside-runs"}) {
            File[] l = new File(base, d).listFiles(File::isDirectory);
            if (l != null) for (File f : l) dirs.add(f);
        }
        dirs.sort(Comparator.comparing(File::getName));

        // events
        List<Ev> events = new ArrayList<>();
        Set<String> seenChat = new HashSet<>(), seenKill = new HashSet<>(), killUuids = new HashSet<>();
        for (File d : dirs) {
            Jsonl.each(new File(d, "chat.jsonl").toPath(), line -> {
                if (!line.contains("key unlocks a nearby vault") && !line.contains("Key Find resulted in a vault key"))
                    return;
                JsonObject o = CaptureRows.object(line);
                if (o == null) return;
                String text = ObsFiles.str(o, "text");
                long t = ObsFiles.lng(o, "t");
                if (text == null || !seenChat.add(t + "|" + text)) return;
                Matcher m = UNLOCK.matcher(text.trim());
                if (m.matches())
                    events.add(new Ev(
                            t,
                            2,
                            null,
                            Integer.parseInt(m.group(1)),
                            Integer.parseInt(m.group(2)),
                            Integer.parseInt(m.group(3))));
                else if (text.trim().equals(KEY_FIND)) events.add(new Ev(t, 1, null, 0, 0, 0));
            });
            Jsonl.each(new File(d, "kills.jsonl").toPath(), line -> {
                JsonObject o = CaptureRows.object(line);
                if (o == null
                        || !"kill".equals(ObsFiles.str(o, "event"))
                        || !"minecraft:overworld".equals(ObsFiles.str(o, "dim"))) return;
                String uuid = ObsFiles.str(o, "uuid");
                if (uuid == null || !seenKill.add(ObsFiles.lng(o, "t") + "/" + uuid)) return;
                boolean attributed = o.has("attributed") && o.get("attributed").getAsBoolean();
                double dist = ObsFiles.dbl(o, "distance");
                if (!KillCredit.creditsArea(attributed, ObsFiles.num(o, "otherPlayersNearby"), dist * dist)) return;
                events.add(new Ev(ObsFiles.lng(o, "t"), 0, o, 0, 0, 0));
                killUuids.add(uuid);
            });
        }
        events.sort(Comparator.comparingLong(Ev::t).thenComparingInt(Ev::order));

        // first-seen points and spawn areas of the killed mobs
        Map<String, First> first = new HashMap<>();
        Map<String, SpawnSet> areaSets = new HashMap<>();
        Map<String, Chests> chests = new HashMap<>();
        for (String w : WORLDS) {
            File obs = new File(base, "map/observations/" + w);
            Jsonl.each(new File(obs, "spawns.jsonl").toPath(), line -> {
                if (!line.contains("\"spawn_seen\"")) return;
                JsonObject o = CaptureRows.object(line);
                String uuid = o == null ? null : ObsFiles.str(o, "uuid");
                if (uuid != null && killUuids.contains(uuid))
                    keepEarliest(
                            first,
                            uuid,
                            new First(
                                    ObsFiles.lng(o, "t"),
                                    ObsFiles.dbl(o, "x"),
                                    ObsFiles.dbl(o, "y"),
                                    ObsFiles.dbl(o, "z"),
                                    ObsFiles.num(o, "areaId")));
            });
            SpawnSet areas = new SpawnSet(w);
            ChestSet cs = new ChestSet(w);
            try { // read only: SpawnStore.load / ChestStore.load may rewrite or back up the files
                String a = ObsFiles.read(new File(obs, "spawns.json")), c = ObsFiles.read(new File(obs, "chests.json"));
                if (a != null)
                    areas = SpawnStore.fromJson(SpawnStore.SCHEMA.upgrade(a).text(), w);
                if (c != null)
                    cs = ChestStore.fromJson(ChestStore.SCHEMA.upgrade(c).text(), w);
            } catch (RuntimeException err) {
                Failures.skipped("VaultKeyReplay.run", err);
                // a damaged file: no areas / vaults of that world
            }
            areaSets.put(w, areas);
            chests.put(w, new Chests(VaultKeyFiles.vaults(cs.chests())));
        }
        File[] debug = new File(base, "debug").listFiles(File::isDirectory);
        if (debug != null)
            for (File d : debug) {
                Jsonl.each(new File(d, "entities.jsonl").toPath(), line -> {
                    if (!line.contains("\"entity_seen\"") || line.contains("\"minecraft:player\"")) return;
                    int i = line.indexOf("\"uuid\":\"");
                    if (i < 0 || i + 44 > line.length() || !killUuids.contains(line.substring(i + 8, i + 44))) return;
                    JsonObject o = Jsonl.object(line);
                    if (o != null)
                        keepEarliest(
                                first,
                                ObsFiles.str(o, "uuid"),
                                new First(
                                        ObsFiles.lng(o, "t"),
                                        ObsFiles.dbl(o, "x"),
                                        ObsFiles.dbl(o, "y"),
                                        ObsFiles.dbl(o, "z"),
                                        0));
                });
            }
        Map<String, double[]> areaOfUuid = new HashMap<>();
        Map<String, Map<Integer, double[]>> areaById = new HashMap<>();
        for (String w : WORLDS) {
            Map<Integer, double[]> byId = new HashMap<>();
            for (SpawnArea a : areaSets.get(w).areas) {
                double[] c = {a.centerX(), a.centerY(), a.centerZ()};
                byId.put(a.id, c);
                for (String u : a.uuids) if (killUuids.contains(u)) areaOfUuid.putIfAbsent(u, c);
            }
            areaById.put(w, byId);
        }

        // existing rows, to stay idempotent
        Map<String, Set<String>> have = new HashMap<>();
        Map<String, JsonlWriter> writers = new HashMap<>();
        for (String w : WORLDS) {
            File f = rows(base, w);
            VaultKeyFiles.Rows r = VaultKeyFiles.read(f);
            Set<String> s = new HashSet<>();
            r.kills().forEach(k -> s.add("k" + k.key()));
            r.keys().forEach(k -> s.add("v" + k.key()));
            have.put(w, s);
        }

        VaultKeyAttribution session = new VaultKeyAttribution();
        int addedKills = 0, addedKeys = 0;
        try {
            for (Ev e : events) {
                if (e.kill() != null) {
                    JsonObject o = e.kill();
                    String uuid = ObsFiles.str(o, "uuid"), name = ObsFiles.str(o, "name");
                    if (name == null) name = "";
                    double[] death = {ObsFiles.dbl(o, "x"), ObsFiles.dbl(o, "y"), ObsFiles.dbl(o, "z")};
                    String w = world(death[0], death[2]);
                    First f = first.get(uuid);
                    double[] fs = f == null ? null : new double[] {f.x(), f.y(), f.z()};
                    double[] area = areaOfUuid.get(uuid);
                    if (area == null && f != null && f.areaId() > 0)
                        area = areaById.get(w).get(f.areaId());
                    boolean elite = o.has("bold") && o.get("bold").getAsBoolean();
                    SpawnPosition.Pos p = SpawnPosition.resolve(w, name, elite, fs, area, death, levels);
                    int[] nv = chests.get(w).nearest(p.x(), p.y(), p.z());
                    VaultKeyRows.Kill k = new VaultKeyRows.Kill(
                            e.t(),
                            uuid,
                            name,
                            ObsFiles.num(o, "tier"),
                            elite,
                            p.x(),
                            p.y(),
                            p.z(),
                            p.src(),
                            death[0],
                            death[1],
                            death[2],
                            ObsFiles.num(o, "otherPlayersNearby"),
                            nv == null ? 0 : nv[0],
                            nv == null ? 0 : nv[1],
                            nv == null ? 0 : nv[2],
                            nv == null ? -1 : VaultKeyStats.dist(p.x(), p.y(), p.z(), nv[0], nv[1], nv[2]));
                    session.onKill(k);
                    if (have.get(w).add("k" + k.key())) {
                        writer(base, writers, w).write(VaultKeyRows.toJson(k));
                        addedKills++;
                    }
                } else if (e.order() == 1) {
                    session.onKeyFind(e.t());
                } else {
                    VaultKeyRows.Key k = session.onUnlock(e.t(), e.vx(), e.vy(), e.vz());
                    if (k == null) continue;
                    String w = world(k.vx(), k.vz());
                    if (have.get(w).add("v" + k.key())) {
                        writer(base, writers, w).write(VaultKeyRows.toJson(k));
                        addedKeys++;
                    }
                }
            }
        } finally {
            writers.values().forEach(JsonlWriter::close);
        }

        Result res = summarize(base, areaSets, chests, addedKills, addedKeys);
        if (writeMarker) {
            File m = new File(base, "map/observations/" + MARKER);
            AtomicFiles.write(m, res.text() + "\n");
            recordMarked(base);
        }
        return res;
    }

    /** The marker is written (or an earlier run left it): records the step in {@code map/observations/migrations.json}. */
    static void recordMarked(File base) {
        ObsSteps.done(new File(base, "map/observations"), ObsSteps.VAULT_KEY_REPLAY);
    }

    /** A world's vaults with a nearest lookup. */
    private static final class Chests {
        final List<int[]> v;

        Chests(List<int[]> v) {
            this.v = v;
        }

        int[] nearest(double x, double y, double z) {
            int[] best = null;
            double bd = Double.MAX_VALUE;
            for (int[] c : v) {
                double d = VaultKeyStats.dist(x, y, z, c[0], c[1], c[2]);
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
            return best;
        }
    }

    private static Result summarize(
            File base, Map<String, SpawnSet> areaSets, Map<String, Chests> chests, int addedKills, int addedKeys) {
        int kills = 0, keys = 0, kf = 0, un = 0, withData = 0, withKeys = 0;
        Map<String, Integer> src = new TreeMap<>();
        for (String w : WORLDS) {
            VaultKeyFiles.Rows r = VaultKeyFiles.read(rows(base, w));
            for (VaultKeyRows.Kill k : r.kills()) src.merge(k.src(), 1, Integer::sum);
            List<VaultKeyStats.Stat> st = VaultKeyStats.compute(
                    chests.get(w).v, r.kills(), r.keys(), VaultKeyFiles.areas(areaSets.get(w).areas));
            for (VaultKeyStats.Stat s : st) {
                kills += s.kills();
                keys += s.keys();
                kf += s.keyFind();
                un += s.unattributed();
                withData++;
                if (s.keys() > 0) withKeys++;
            }
        }
        return new Result(addedKills, addedKeys, kills, keys, kf, un, withData, withKeys, src);
    }

    static File rows(File base, String world) {
        return Observations.file(base, world, VaultKeyFiles.ROWS);
    }

    private static JsonlWriter writer(File base, Map<String, JsonlWriter> m, String world) {
        return m.computeIfAbsent(world, w -> {
            File f = rows(base, w);
            f.getParentFile().mkdirs();
            return new JsonlWriter(f);
        });
    }

    private static void keepEarliest(Map<String, First> m, String uuid, First f) {
        First o = m.get(uuid);
        if (o == null || f.t() < o.t()) m.put(uuid, f);
    }

    private VaultKeyReplay() {}
}
