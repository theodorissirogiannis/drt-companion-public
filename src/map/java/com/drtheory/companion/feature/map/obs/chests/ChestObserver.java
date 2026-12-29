package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.core.domain.VaultChests;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.ObsIo;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * DR loot chests learned during play (always on while the telemetry module captures, like {@code PondObserver}; per map
 * world from {@link MapModule#world()}, so nothing is recorded in dungeons, rifts or realms, where there is no world). Fed
 * by {@code ChestTracker}: DR's loot chests are vault blocks. {@link #vaultSeen} when a scan finds one, {@link #seen} when a
 * particle above it names its type, {@link #vaultState} / {@link #opened} when it opens (its block state turns to
 * unlocking, or the unlock message names it; one opening reported by both counts once). Legacy dispensers: {@link #seen}
 * by particle and {@link #opened} when the block disappears. File {@code drt-companion/map/observations/<world>/chests.json}: loaded
 * on first use so chests accumulate over sessions, rewritten at most every {@value #SAVE_MS} ms when changed, on
 * disconnect, on game exit and before a capture copies the observations ({@link #saveNow}).
 * <p>
 * Tier: derived from the spawn areas observed near the chest ({@link ChestTiers}), again whenever the world's spawn areas change;
 * where none is near, the tier of the nearest wiki sub-region within 160 blocks ({@link WorldCatalog#locate}'s rule), Andalucia only
 * (Avalon City has its own coordinates); 0 (unknown) otherwise.
 */
public final class ChestObserver {

    private static final long SAVE_MS = 10_000L, ACCRUE_MS = 500L;
    private static final Map<String, ChestSet> SETS = new HashMap<>();
    private static final Map<String, Future<?>> TASKS = new HashMap<>();
    private static long lastSave;

    public static void init(ModuleContext ctx) {
        ctx.lifecycle().onStop("chest-observer", ChestObserver::saveAll);
    }

    /** Saves changed sets every {@value #SAVE_MS} ms; called from the client tick. */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        accrue(mc, now);
        retier(now);
        if (now - lastSave < SAVE_MS) return;
        lastSave = now;
        for (Map.Entry<String, ChestSet> e : SETS.entrySet())
            if (e.getValue().dirty)
                TASKS.put(e.getKey(), ChestStore.saveAsync(file(e.getKey()), e.getValue())); // off the frame
    }

    private static long lastAccrue, lastRetier;
    /** Per world: the spawn-set version and the chest count the tiers were last derived at. */
    private static final Map<String, long[]> TIERED = new HashMap<>();

    private static final long RETIER_MS = 2_000L;

    /**
     * Tiers follow the spawn areas: every {@value #RETIER_MS} ms a loaded world whose spawn areas changed (or that has new chests)
     * derives its chests' tiers again ({@link ChestTiers}); the first time is right after the world's chests load.
     */
    private static void retier(long now) {
        if (now - lastRetier < RETIER_MS) return;
        lastRetier = now;
        for (Map.Entry<String, ChestSet> e : SETS.entrySet()) retierWorld(e.getKey(), e.getValue());
    }

    private static void retierWorld(String world, ChestSet s) {
        long sv = SpawnLayer.version(world);
        long[] seen = TIERED.get(world);
        if (seen != null && seen[0] == sv && seen[1] == s.size()) return;
        long t0 = Perf.start();
        s.retier(ChestTiers.index(SpawnLayer.areas(world)));
        TIERED.put(world, new long[] {sv, s.size()});
        Perf.end(MapPerfKeys.OBS_SAVE, t0);
    }

    /** Every {@value #ACCRUE_MS} ms: untyped chests near the player with their chunk loaded collect time towards "plain" ({@link ChestSet#accrueNear}). */
    private static void accrue(Minecraft mc, long now) {
        if (now - lastAccrue < ACCRUE_MS) return;
        long dt = Math.min(now - lastAccrue, 2 * ACCRUE_MS); // a pause (menu, lag) does not count as time spent near
        lastAccrue = now;
        String world = recordingWorld();
        if (world == null || dt <= 0) return;
        ChestSet s = SETS.get(world);
        if (s == null) return;
        ClientLevel level = mc.level;
        s.accrueNear(
                mc.player.getX(),
                mc.player.getY(),
                mc.player.getZ(),
                dt,
                (cx, cz) -> level.getChunkSource().hasChunk(cx, cz));
    }

    /** A typed particle was seen over a chest ({@link ChestFinder}): recorded at its block, or at the particle's floor with block "none". */
    public static void discovered(ChestFinder.Found f, String type) {
        String world = recordingWorld(f.x(), f.z());
        if (world == null || type == null || !ChestFinder.accepts(f.block())) return;
        set(world)
                .discovered(
                        f.x(), f.y(), f.z(), f.block(), type, tierAt(world, f.x(), f.z()), System.currentTimeMillis());
    }

    /** The unlock message named a position: the opening goes to the recorded chest within 2.5 blocks of it, else to the position itself. */
    public static void openedNear(int x, int y, int z) {
        String world = recordingWorld(x, z);
        if (world == null) return;
        ChestSet s = set(world);
        Chest c = s.nearest(x + 0.5, y + 0.5, z + 0.5, 2.5);
        s.opened(
                c == null ? x : c.x,
                c == null ? y : c.y,
                c == null ? z : c.z,
                null,
                tierAt(world, x, z),
                System.currentTimeMillis());
    }

    /** A chest's reward was the Miscellaneous one ({@link VaultChests#isMiscReward}): the chest is Miscellaneous. */
    public static void rewardMisc(int x, int y, int z) {
        String world = recordingWorld(x, z);
        if (world == null) return;
        set(world).seen(x, y, z, ChestSet.MISC, 0, System.currentTimeMillis());
    }

    /** A chest block (trial spawner / vault) is at the position (found by a scan), with its block state; type unknown until a particle types it. */
    public static void chestSeen(int x, int y, int z, String block, String state, boolean ominous) {
        String world = recordingWorld(x, z);
        if (world == null || !ChestFinder.accepts(block)) return;
        long now = System.currentTimeMillis();
        ChestSet s = set(world);
        s.discovered(x, y, z, block, null, tierAt(world, x, z), now);
        s.state(x, y, z, state, ominous, now);
    }

    /** A chest block's state changed (recorded; whether it means an opening is {@link VaultChests#opensOn}'s call, made by the caller). */
    public static void chestState(int x, int y, int z, String block, String state, boolean ominous) {
        chestSeen(x, y, z, block, state, ominous);
    }

    /** The recorded type of the chest at the position in the world being played ("unknown" when none or not recording). */
    public static String typeAt(int x, int y, int z) {
        String world = MapModule.observedWorld();
        ChestSet s = world == null ? null : SETS.get(world);
        Chest c = s == null ? null : s.at(x, y, z);
        return c == null ? ChestSet.UNKNOWN : c.type;
    }

    /** The chests of a map world: the live set for the active one, else what the file holds (read once per launch). */
    public static List<Chest> chests(String world) {
        return world == null ? List.of() : set(world).chests();
    }

    /** The change counter of a world's chests (the map's spatial index rebuilds when it moves). */
    public static long version(String world) {
        return world == null ? 0 : set(world).version();
    }

    /** Writes whatever is unsaved for the world (before a capture copies the observations). */
    public static void saveNow(String world) {
        ChestSet s = world == null ? null : SETS.get(world);
        if (s != null && s.dirty) TASKS.put(world, ChestStore.saveAsync(file(world), s));
        Future<?> t = world == null ? null : TASKS.remove(world);
        if (t != null)
            ObsIo.await(
                    t); // on disk before a capture copies the folder (and never out of order with a background save)
    }

    public static void saveAll() {
        for (String w : SETS.keySet()) saveNow(w);
    }

    /** The world chests are recorded into right now, or null (not capturing, no player, not a map world). */
    /**
     * As {@link #recordingWorld()}, and null when the position is not inside that world (right after a teleport between Andalucia and Avalon
     * City the region tab still names the old one while the scan already reads the new chunks: Avalon spawners would be filed under
     * Andalucia that way, see {@link MapWorld#contains}).
     */
    private static String recordingWorld(int x, int z) {
        String world = recordingWorld();
        return world != null && MapWorld.contains(world, x, z) ? world : null;
    }

    private static String recordingWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (!Session.saving() || mc == null || mc.player == null || mc.level == null) return null;
        return MapModule.observedWorld();
    }

    static int tierAt(String world, int x, int z) {
        return MapWorld.ANDALUCIA.equals(world) ? WorldCatalog.tierAt(x, z) : 0;
    }

    private static ChestSet set(String world) {
        ChestSet s = SETS.computeIfAbsent(world, w -> {
            ChestSet live = ChestStore.load(file(w), w);
            wikiTiers(w, live);
            retierWorld(w, live); // derived at load, as the world's spawn areas load with it
            return live;
        });
        if (PackLayer.stale(
                PACK_MERGED,
                world)) { // the pack was attached or replaced since this world was last merged (also before the set
            // existed)
            String pack = PackLayer.text(world, "chests.json");
            if (pack != null)
                try {
                    s.mergeUnder(ChestStore.fromJson(pack, world));
                    wikiTiers(world, s);
                    retierWorld(world, s);
                } catch (RuntimeException err) {
                    Failures.skipped("ChestObserver.set", err);
                }
        }
        return s;
    }

    /** The pack generation each world's chests were last merged at. */
    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static void wikiTiers(String w, ChestSet s) {
        if (MapWorld.ANDALUCIA.equals(w))
            for (Chest c : s.chests()) {
                int wt = tierAt(w, c.x, c.z);
                if (wt > 0) c.wikiTier = wt;
            }
    }

    private static File file(String world) {
        return Observations.file(Session.baseDir(), world, "chests.json");
    }

    private ChestObserver() {}
}
