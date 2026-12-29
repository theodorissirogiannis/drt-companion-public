package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.obs.DungeonBosses;
import com.drtheory.companion.feature.map.obs.ObsIo;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.live.api.LiveLayer;
import com.drtheory.companion.feature.map.obs.live.api.LiveMob;
import com.drtheory.companion.feature.map.obs.live.api.LiveSnapshot;
import com.drtheory.companion.feature.map.obs.spawns.api.HotPromotions;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import com.drtheory.companion.feature.map.vaultkeys.api.VaultKeyCategory;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;

/**
 * Mob spawn areas learned during play (always on while the telemetry module captures, like
 * {@code PondObserver}; per map world from {@link MapModule#spawnWorld()}: the overworld's two worlds and the dungeon you are in, under its own key). Files under
 * {@code drt-companion/map/observations/<world>/}: {@code spawns.json} ({@link SpawnSet}; loaded on start so counts
 * accumulate over sessions, rewritten at most every 10 s when changed, on disconnect and before a capture is finished),
 * the append-only {@code spawns.jsonl}
 * ({@code spawn_seen}: one row per first sighting of a mob UUID; {@code spawn_kill}: one per kill credited to an area).
 * <p>
 * Tracking is by polling: every {@value LiveEntities#POLL_MS} ms {@link LiveEntities#snapshot} is read (one scan of the
 * client's entity list, shared with the map overlay) and its mobs go to {@link SpawnSet#observe}. Mobs are keyed by
 * UUID, so re-seeing a mob, a mob leaving range and coming back, or a relog (same UUID, new entity id) never count twice.
 * Kills come from {@code KillTracker} (a mob you hit that died or vanished within the attribution window) through
 * {@link #onKill}. Loot slimes are not recorded, and neither are the spots where chat announces a named elite
 * ({@link SpawnCleanup} removed what earlier jars saved of both). A level change, disconnect or capture stop forgets nothing already learned.
 */
public final class SpawnObserver {

    private static final long SAVE_MS = 10_000L;

    private static final Map<String, SpawnSet> SETS = new HashMap<>();
    private static String activeWorld;
    private static long lastSampleAt, lastSave;
    private static Future<?> lastSaveTask;
    private static JsonlWriter writer;
    private static String writerWorld;

    public static void tick(Minecraft mc) {
        if (!Session.saving() || mc.player == null || mc.level == null) {
            forget();
            return;
        }
        String world = MapModule.spawnWorld();
        if (world == null) {
            forget();
            return;
        }
        if (!world.equals(activeWorld)) {
            saveActive();
            activeWorld = world;
        }
        LiveSnapshot snap = LiveLayer.snapshot(mc);
        if (snap.at() == lastSampleAt) return; // nothing newer than the last sample
        lastSampleAt = snap.at();
        SpawnSet set = spawnSet(world);
        hotZoneCleanup(world, set);
        for (SpawnSet.Sighting s : set.observe(settled(snap), mc.player.getX(), mc.player.getZ(), snap.at())) {
            LiveMob m = s.mob();
            VaultKeyCategory.sighting(m);
            write(
                    world,
                    Session.baseRow("spawn_seen")
                            .put("areaId", s.areaId())
                            .put("uuid", m.uuid())
                            .put("name", m.name())
                            .put("base", m.base())
                            .put("level", m.level())
                            .put("tier", m.tier())
                            .put("elite", m.elite())
                            .put("x", Math.round(m.x()))
                            .put("y", Math.round(m.y()))
                            .put("z", Math.round(m.z()))
                            .put("respawnMs", s.respawnMs()));
        }
        if (set.dirty && snap.at() - lastSave >= SAVE_MS) {
            lastSave = System.currentTimeMillis();
            lastSaveTask = SpawnStore.saveAsync(
                    file(world, "spawns.json"), set); // the JSON is printed and written off the frame
        }
    }

    /** The snapshot's mobs without elites seen so recently that a hot zone's promotion burst may still follow ({@link HotPromotions#pending}). */
    private static List<LiveMob> settled(LiveSnapshot snap) {
        List<LiveMob> out = new ArrayList<>(snap.mobs().size());
        for (LiveMob m : snap.mobs()) if (!(m.elite() && HotPromotions.SHARED.pending(m.uuid(), snap.at()))) out.add(m);
        return out;
    }

    /** A kill credited to you (KillTracker: hit within the attribution window, then died or vanished). */
    public static void onKill(String uuid, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (!Session.saving()
                || mc.player == null
                || activeWorld == null
                || !activeWorld.equals(MapModule.spawnWorld())) return;
        SpawnArea a = spawnSet(activeWorld).kill(uuid, System.currentTimeMillis());
        if (a == null) return;
        write(
                activeWorld,
                Session.baseRow("spawn_kill")
                        .put("areaId", a.id())
                        .put("uuid", uuid)
                        .put("base", a.base())
                        .put("tier", a.tier())
                        .put("x", Math.round(x))
                        .put("y", Math.round(y))
                        .put("z", Math.round(z)));
    }

    /** The areas of a map world: the live set for the active one, else what the file holds (read once per launch). */
    public static List<SpawnArea> areas(String world) {
        if (world == null) return List.of();
        SpawnSet s = spawnSet(world);
        List<DungeonBosses.Boss> bosses = DungeonBosses.of(world);
        if (bosses.isEmpty()) return Collections.<SpawnArea>unmodifiableList(s.areas);
        List<SpawnArea> l = new ArrayList<SpawnArea>(
                s.areas); // the dungeon's bosses at their fixed fight spots (drawn as named elites)
        for (int i = 0; i < bosses.size(); i++) l.add(SpawnAreaData.ofBoss(bosses.get(i), i));
        return l;
    }

    /** The spawn area of a mob UUID in a map world ({@code VaultKeyObserver}), or null when it was not seen in one. */
    public static SpawnArea areaOf(String world, String uuid) {
        return world == null ? null : spawnSet(world).areaOf(uuid);
    }

    /** The change counter of a world's spawn areas (the map's spatial index rebuilds when it moves). */
    public static long version(String world) {
        return world == null ? 0 : spawnSet(world).version();
    }

    /** Writes whatever is unsaved for the world (spawns.json) and flushes the jsonl: a capture copies the folder right after. */
    public static void saveNow(String world) {
        if (world == null) return;
        cleanUpOnce();
        SpawnSet s = SETS.get(world);
        if (s != null && s.dirty) save(world, s);
        if (lastSaveTask != null) { // an earlier background save must be on disk before a capture copies the folder
            ObsIo.await(lastSaveTask);
            lastSaveTask = null;
        }
        flush();
    }

    public static void flush() {
        if (writer != null) writer.flush();
    }

    private static void write(String world, Json row) {
        if (writer == null || !world.equals(writerWorld)) {
            if (writer != null) writer.close();
            File f = file(world, "spawns.jsonl");
            f.getParentFile().mkdirs();
            writer = new JsonlWriter(f);
            writerWorld = world;
        }
        writer.write(row.toString());
    }

    private static final Set<String> CLEANED = new HashSet<>();

    /**
     * The one-off hot-zone clean-up ({@link HotZoneCleanup}) of the local data: once per world, behind a marker file next to
     * spawns.json, as soon as the region outlines are loaded (a world without them is tried again later). It changes only Andalucia's areas
     * in {@value HotZoneCleanup#REGION}; the set is saved before the marker is written.
     */
    private static void hotZoneCleanup(String world, SpawnSet set) {
        if (!MapWorld.ANDALUCIA.equals(world) || CLEANED.contains(world)) return;
        File marker = file(world, HotZoneCleanup.MARKER);
        if (marker.isFile()) {
            CLEANED.add(world);
            HotZoneCleanup.recordMarked(marker.getParentFile());
            return;
        }
        AtlasData d = AtlasStore.data();
        if (d == null) return; // no region data: nothing to cut the region from
        int n = HotZoneCleanup.apply(set, (x, z) -> HotZone.sameRegion(HotZoneCleanup.REGION, d.regionAt(world, x, z)));
        CLEANED.add(world);
        try {
            if (n > 0) save(world, set);
            HotZoneCleanup.markDone(marker.getParentFile(), n);
        } catch (IOException err) {
            Failures.skipped(
                    "SpawnObserver.hotZoneCleanup",
                    err); // no marker: it runs again next launch, and finds nothing left to change
        }
        if (Channels.EVENTS.on())
            Channels.EVENTS.write(new ChannelRow.Hud(
                    Session.baseRow("hot_zone_cleanup").put("world", world).put("areasChanged", n)));
    }

    private static boolean cleaned;

    /** Runs {@link SpawnCleanup} over every world folder once per launch, before anything reads or writes them. */
    private static void cleanUpOnce() {
        File base = Session.baseDir();
        if (cleaned || base == null) return;
        cleaned = true;
        SpawnCleanup.runAll(new File(base, "map/observations"));
    }

    private static SpawnSet spawnSet(String world) {
        cleanUpOnce();
        SpawnSet s = SETS.computeIfAbsent(world, w -> {
            SpawnSet loaded = SpawnStore.load(file(w, "spawns.json"), w);
            loaded.dropFixedBosses(); // areas recorded where a boss talked (saved by the normal path, as the set is
            // dirty)
            loaded.dropChanceSpawns();
            loaded.dropIgnored(); // mobs the dungeon does not count (the Towers' Void Rats)
            loaded.reclassifyNamed(CompanionConfig.namedElites()); // named elites with a plain plate
            return loaded;
        });
        if (PackLayer.stale(PACK_SPAWNS, world)) { // the pack was attached or replaced since this world was last merged
            String pack = PackLayer.text(world, "spawns.json");
            if (pack != null)
                try {
                    s.mergeUnder(SpawnStore.fromJson(pack, world));
                    s.dropFixedBosses();
                    s.dropChanceSpawns(); // a pack of an earlier jar still has them
                    s.dropIgnored();
                    s.reclassifyNamed(CompanionConfig.namedElites());
                } catch (RuntimeException err) {
                    Failures.skipped("SpawnObserver.spawnSet", err);
                }
        }
        return s;
    }

    private static final Map<String, Long> PACK_SPAWNS = new HashMap<>();

    private static File file(String world, String name) {
        return Observations.file(Session.baseDir(), world, name);
    }

    private static void save(String world, SpawnSet set) {
        lastSaveTask = SpawnStore.saveAsync(
                file(world, "spawns.json"), set); // same thread as the periodic saves: never out of order
        ObsIo.await(lastSaveTask);
        lastSaveTask = null;
        lastSave = System.currentTimeMillis();
    }

    private static void saveActive() {
        if (activeWorld != null) saveNow(activeWorld);
    }

    /** Not capturing / no map world: nothing is tracked. */
    private static void forget() {
        if (activeWorld == null) return;
        saveActive();
        activeWorld = null;
        lastSampleAt = 0;
    }

    public static void onDisconnect() {
        forget();
        flush();
    }

    private SpawnObserver() {}
}
