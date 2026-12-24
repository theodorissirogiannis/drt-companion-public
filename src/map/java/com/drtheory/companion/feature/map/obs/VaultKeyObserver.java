package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.core.io.LogTag;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/**
 * Samples which mobs drop a vault's key, in the worlds where chests are observed (Andalucia, Avalon City, Weferi Island), and keeps the
 * observed drop chance per vault ({@link VaultKeyStats}), which replaces the unofficial list as the chests' key data ({@link ChestKeys#setSource}).
 * <ul>
 * <li>{@link #onKill}: each kill credited to you ({@link KillCredit}) becomes a {@code vk_kill} row with the mob's <b>spawn position</b>
 *     ({@link SpawnPosition}: its first-seen point by UUID, snapped to the nearest bundled spawner or its spawn area; the death position
 *     only when nothing else is known).</li>
 * <li>{@link #onChat}: {@code The key unlocks a nearby vault at x, y, z!} becomes a {@code vk_key} row ({@link VaultKeyAttribution}: the
 *     dropper is the latest kill within 3 s; a {@code Your Key Find resulted in a vault key.} line before it marks a Key Find key).</li>
 * </ul>
 * Rows go to {@code map/observations/<world>/vault_keys.jsonl}; {@code vault_keys.json} is the summary rebuilt from them (every
 * {@value #REFRESH_MS} ms when something changed, on disconnect and before a capture copies the folder) and the one a shared pack carries.
 * Rows are read and written on one background thread; the statistics are computed there from a snapshot taken on the main thread. The first time,
 * the logs already on disk are replayed ({@link VaultKeyReplay}, marker {@value VaultKeyReplay#MARKER}; delete the marker to run it again).
 */
public final class VaultKeyObserver {

    private static final long REFRESH_MS = 10_000L;
    private static final int FIRST_CAP = 40_000;
    private static final Pattern UNLOCK =
            Pattern.compile("^The key unlocks a nearby vault at (-?\\d+), (-?\\d+), (-?\\d+)!$");
    private static final String KEY_FIND = "Your Key Find resulted in a vault key.";

    /** One world's rows in memory; guarded by itself. */
    private static final class WorldRows {
        final List<VaultKeyRows.Kill> kills = new ArrayList<>();
        final List<VaultKeyRows.Key> keys = new ArrayList<>();
        final Set<String> killIds = new HashSet<>(), keyIds = new HashSet<>();
        boolean loadRequested, loaded, dirty;
        long lastRefresh = -1, chestVersion = -1, packGen = -1;
        JsonlWriter writer; // only used on the IO thread
        int[][] vaults = new int[0][];
    }

    private static final Map<String, WorldRows> ROWS = new HashMap<>();
    private static final Map<String, double[]> FIRST = new LinkedHashMap<>(1024, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, double[]> e) {
            return size() > FIRST_CAP;
        }
    };
    private static final VaultKeyAttribution SESSION = new VaultKeyAttribution();
    private static ExecutorService exec;
    private static volatile boolean replayStarted, replayDone;

    public static void init(ModuleContext ctx) {
        ChestKeys.setSource(VaultKeyStats.SOURCE);
        ctx.lifecycle().onStop("vault-key-observer", VaultKeyObserver::flushAll);
    }

    private static synchronized ExecutorService exec() {
        if (exec == null)
            exec = Workers.register("drt-vault-keys", "map", Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "drt-vault-keys");
                t.setDaemon(true);
                return t;
            }));
        return exec;
    }

    private static boolean recording() {
        return Session.capturing() && AdvancedMapSettings.sampling();
    }

    private static WorldRows rows(String world) {
        synchronized (ROWS) {
            return ROWS.computeIfAbsent(world, w -> new WorldRows());
        }
    }

    /** A mob seen for the first time (from {@link SpawnObserver}): its first-seen point, the one the spawn position is found from. */
    public static void sighting(LiveMob m) {
        FIRST.putIfAbsent(m.uuid(), new double[] {m.x(), m.y(), m.z()});
    }

    /** Every few seconds, from the client tick: loads a world's rows once, starts the replay once, and refreshes the statistics when something changed. */
    public static void tick(Minecraft mc) {
        if (!Session.capturing() || mc.player == null) return;
        String world = MapModule.observedWorld();
        if (world == null) return;
        if (!replayStarted) startReplay();
        WorldRows w = rows(world);
        long now = System.currentTimeMillis();
        synchronized (w) {
            if (!w.loadRequested) {
                w.loadRequested = true;
                exec().submit(() -> load(world, w));
                return;
            }
            if (!w.loaded || !replayDone) return;
            long cv = ChestObserver.version(world), pg = PackLayer.generation();
            if (cv != w.chestVersion || pg != w.packGen) w.dirty = true;
            if (!w.dirty || now - w.lastRefresh < REFRESH_MS) return;
            w.dirty = false;
            w.lastRefresh = now;
            w.chestVersion = cv;
            w.packGen = pg;
        }
        refresh(world, w);
    }

    /** Snapshot on the main thread, computation and files on the IO thread. */
    private static void refresh(String world, WorldRows w) {
        List<int[]> vaults = VaultKeyFiles.vaults(ChestObserver.chests(world));
        List<VaultKeyStats.Area> areas = VaultKeyFiles.areas(SpawnObserver.areas(world));
        List<VaultKeyRows.Kill> kills;
        List<VaultKeyRows.Key> keys;
        synchronized (w) {
            kills = new ArrayList<>(w.kills);
            keys = new ArrayList<>(w.keys);
            w.vaults = vaults.toArray(new int[0][]);
        }
        String pack = PackLayer.text(world, VaultKeyFiles.SUMMARY);
        File summary = file(world, VaultKeyFiles.SUMMARY);
        exec().submit(() -> {
            List<VaultKeyStats.Stat> own = VaultKeyStats.compute(vaults, kills, keys, areas);
            AtomicFiles.tryWrite(summary, VaultKeyStats.toJson(world, own));
            VaultKeyStats.SOURCE.set(
                    world, pack == null ? own : VaultKeyStats.mergeUnder(own, VaultKeyStats.fromJson(pack)));
        });
    }

    private static void load(String world, WorldRows w) {
        VaultKeyFiles.Rows r = VaultKeyFiles.read(file(world, VaultKeyFiles.ROWS));
        synchronized (w) {
            for (VaultKeyRows.Kill k : r.kills()) if (w.killIds.add(k.key())) w.kills.add(k);
            for (VaultKeyRows.Key k : r.keys()) if (w.keyIds.add(k.key())) w.keys.add(k);
            w.loaded = true;
            w.dirty = true;
        }
    }

    private static void startReplay() {
        replayStarted = true;
        File base = Session.baseDir();
        if (new File(base, "map/observations/" + VaultKeyReplay.MARKER).isFile()) {
            replayDone = true;
            VaultKeyReplay.recordMarked(base);
            return;
        }
        exec().submit(() -> {
            try {
                VaultKeyReplay.Result res = VaultKeyReplay.run(base, SpawnLevels.bundled(), true);
                LoggerFactory.getLogger("DRT Companion map").info(LogTag.MAP + "Vault key replay: {}", res.text());
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("DRT Companion map")
                        .warn(LogTag.MAP + "Vault key replay failed: {}", e.toString());
            } finally {
                synchronized (ROWS) { // the replay wrote rows the loaded lists lack: read them again
                    for (WorldRows w : ROWS.values())
                        synchronized (w) {
                            w.loadRequested = false;
                            w.loaded = false;
                        }
                }
                replayDone = true;
            }
        });
    }

    /** A kill credited to you: the row with the mob's spawn position. Ignored when not recording or not in a map world. */
    public static void onKill(
            String uuid, String name, int tier, boolean elite, double x, double y, double z, int others) {
        Minecraft mc = Minecraft.getInstance();
        String world = mc.player == null || !recording() ? null : MapModule.observedWorld();
        if (world == null || !MapWorld.contains(world, x, z)) return;
        SpawnArea a = SpawnObserver.areaOf(world, uuid);
        double[] area = a == null ? null : new double[] {a.centerX(), a.centerY(), a.centerZ()};
        SpawnPosition.Pos p = SpawnPosition.resolve(
                world, name, elite, FIRST.get(uuid), area, new double[] {x, y, z}, SpawnLevels.bundled());
        WorldRows w = rows(world);
        int[] nv = nearest(w, p);
        VaultKeyRows.Kill k = new VaultKeyRows.Kill(
                System.currentTimeMillis(),
                uuid,
                name,
                tier,
                elite,
                p.x(),
                p.y(),
                p.z(),
                p.src(),
                x,
                y,
                z,
                others,
                nv == null ? 0 : nv[0],
                nv == null ? 0 : nv[1],
                nv == null ? 0 : nv[2],
                nv == null ? -1 : VaultKeyStats.dist(p.x(), p.y(), p.z(), nv[0], nv[1], nv[2]));
        SESSION.onKill(k);
        synchronized (w) {
            if (!w.killIds.add(k.key())) return;
            w.kills.add(k);
            w.dirty = true;
        }
        append(world, w, VaultKeyRows.toJson(k));
    }

    private static int[] nearest(WorldRows w, SpawnPosition.Pos p) {
        int[] best = null;
        double bd = Double.MAX_VALUE;
        int[][] vs;
        synchronized (w) {
            vs = w.vaults;
        }
        for (int[] v : vs) {
            double d = VaultKeyStats.dist(p.x(), p.y(), p.z(), v[0], v[1], v[2]);
            if (d < bd) {
                bd = d;
                best = v;
            }
        }
        return best;
    }

    /** A clean chat line: the unlock line becomes a key row, the Key Find line marks the next one. */
    public static void onChat(String clean) {
        if (!recording()) return;
        String t = clean.trim();
        if (KEY_FIND.equals(t)) {
            SESSION.onKeyFind(System.currentTimeMillis());
            return;
        }
        Matcher m = UNLOCK.matcher(t);
        if (!m.matches()) return;
        String world = MapModule.observedWorld();
        int vx = Integer.parseInt(m.group(1)), vy = Integer.parseInt(m.group(2)), vz = Integer.parseInt(m.group(3));
        if (world == null || !MapWorld.contains(world, vx, vz)) return;
        VaultKeyRows.Key k = SESSION.onUnlock(System.currentTimeMillis(), vx, vy, vz);
        if (k == null) return;
        WorldRows w = rows(world);
        synchronized (w) {
            if (!w.keyIds.add(k.key())) return;
            w.keys.add(k);
            w.dirty = true;
        }
        append(world, w, VaultKeyRows.toJson(k));
    }

    /** Appends on the IO thread (after any replay in progress, so lines never interleave). */
    private static void append(String world, WorldRows w, String line) {
        exec().submit(() -> {
            if (w.writer == null) {
                File f = file(world, VaultKeyFiles.ROWS);
                f.getParentFile().mkdirs();
                w.writer = new JsonlWriter(f);
            }
            w.writer.write(line);
        });
    }

    /** Flushes the rows of a world and rewrites its summary now (before a capture copies the folder). */
    public static void saveNow(String world) {
        if (world == null) return;
        WorldRows w;
        synchronized (ROWS) {
            w = ROWS.get(world);
        }
        if (w == null) return;
        try {
            exec().submit(() -> {
                        if (w.writer != null) w.writer.flush();
                    })
                    .get(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
            // retried at the next save
        }
    }

    public static void flushAll() {
        List<String> worlds;
        synchronized (ROWS) {
            worlds = new ArrayList<>(ROWS.keySet());
        }
        worlds.forEach(VaultKeyObserver::saveNow);
    }

    private static File file(String world, String name) {
        return Observations.file(Session.baseDir(), world, name);
    }

    private VaultKeyObserver() {}
}
