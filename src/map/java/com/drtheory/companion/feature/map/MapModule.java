package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.config.CaveMode;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import com.drtheory.companion.feature.map.obs.places.api.PlaceLayers;
import com.drtheory.companion.feature.map.obs.routes.api.RouteLayer;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.session.SessionLocation;
import com.drtheory.companion.platform.session.SharedDungeon;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Wires the map module into the mod: the live tile store ({@code drt-companion/map/live}), its GPU textures, the chunk
 * scanner and the world the player is in ({@link MapWorld}), plus the read-only map pack ({@link MapPacks#pack()}); the screen
 * shows pack over live ({@link MapSource}).
 * <p>
 * Tick: resolve the world from the dimension and DR's region tab; no world = nothing is scanned (queued chunks are kept
 * while the player is in the overworld, so the ground loaded before the tab showed is still filed once it does).
 * {@link LevelGuard}: a new client level (join, shard switch, respawn, disconnect) resets the world to unknown, and it
 * only resolves again from a region tab drawn after that change. When the world changes, every loaded chunk near the player is queued again. A position jump of more than 64 blocks in
 * one tick (teleport; Avalon is entered by one) pauses scanning for 3 s so the region tab can catch up before new ground
 * is filed under the old world.
 * <p>
 * Underground layers: each tick the player's band (floor(feet y / 16)) and whether they are underground
 * ({@link UndergroundTracker}: sky light 0 at the eyes, or little sky light well below the surface) are worked out; with
 * the "Map caves" mode ({@link CaveMode}) they decide whether {@link CaveScanner} runs. Turning it on, or moving
 * {@value #REBAND_BANDS} bands from the last underground scan, re-queues the chunks within {@value #UNDER_RADIUS} chunks
 * so the stored band window follows the player.
 */
public final class MapModule {

    /** CPU tiles kept (1 MB each) and GPU textures kept (1 MB each); the zoomed-out map shows up to 64 tiles at once. */
    public static final int MAX_CPU_TILES = 96, MAX_GPU_TEXTURES = 64;
    /** The region tab counts as showing while it was read within this many ms. */
    private static final long TAB_FRESH_MS = 3000L;

    private static final double TELEPORT_BLOCKS = 64.0;
    private static final long HOLD_MS = 3000L;
    private static final int REQUEUE_RADIUS = 32;
    private static final int UNDER_RADIUS = 12, REBAND_BANDS = 3;

    private static TileStore live;
    private static TileTextures liveTextures;
    private static String world; // last resolved world (null = none)
    private static String worldDim; // the dimension the world was resolved in
    private static String lastDim;
    /** The position-based world for drawing only, and whether the player is in the overworld (see {@link #drawWorld}). */
    private static String drawFallback;

    private static boolean inOverworld;
    private static long dimSinceMs;
    private static long holdUntilMs;
    private static double lastX, lastZ;
    private static boolean havePos;
    private static final LevelGuard GUARD = new LevelGuard();
    private static final UndergroundTracker UNDERGROUND = new UndergroundTracker();
    private static int playerBand, lastScanBand;
    private static boolean caveWasOn, wasPaused;
    /** Shared by the live surface and cave scan. */
    private static final ScanBudget SCAN_BUDGET = new ScanBudget(ChunkScanner.budgetNanos());

    /**
     * The module's hooks into the host, at registration: the built-in pack sources, the pack source service, the resource reload
     * and the stop. The stores and the pack are opened by {@link #start}, once the game's data folder is known.
     */
    public static void register(ModuleContext ctx) {
        MapPacks.register(ctx);
        ctx.lifecycle().onStop("map", () -> {
            RegionLayer.saveAll();
            RouteLayer.saveAll();
            if (live != null) live.close();
            MapPacks.stop();
            PlaceLayers.saveVillages();
            OreLayer.saveAll();
            ScanStore.saveAll(true);
        });
    }

    /** Opens the live tile store and the map pack (once the host has started; the game's data folder is known). */
    public static void start() {
        Path root = Session.baseDir().toPath().resolve("map").resolve("live");
        ExecutorService io = Workers.register("drt-map-io", "map", Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "drt-map-io");
            t.setDaemon(true);
            return t;
        }));
        live = new TileStore(root, io, MAX_CPU_TILES);
        liveTextures = new TileTextures("live", MAX_GPU_TEXTURES);
        MapPacks.start();
    }

    /** Queue lengths for the perf row (JSON object). */
    public static String perfQueues() {
        return "{\"surface\":" + ChunkScanner.queued() + ",\"cave\":" + CaveScanner.queued() + ",\"tilesCached\":"
                + (live == null ? 0 : live.cachedCount()) + "}";
    }

    public static TileStore live() {
        return live;
    }

    public static TileTextures liveTextures() {
        return liveTextures;
    }

    /** The map world the player is in right now (null = none); updated every tick. */
    public static String world() {
        return world;
    }

    /**
     * The world to draw: {@link #world()}, else (overworld, no region tab {@value MapWorld#FALLBACK_AFTER_MS} ms after a level change) the one
     * the player's position names ({@link MapWorld#drawFallback}). Only the maps and the minimap draw with it: scanning, sampling and every
     * observer keep to {@link #world()}, which stays null until a tab is seen, so no chunk is filed under a guessed world.
     */
    public static String drawWorld() {
        return world != null ? world : drawFallback;
    }

    /** Whether the map is waiting for DR's region tab in the overworld (a level just changed and the fallback has not taken over yet). */
    public static boolean waitingForTab() {
        return world == null && drawFallback == null && inOverworld;
    }

    /** The dimension {@link #world()} was resolved in (null = no world): the world is only valid while the player is still in it. */
    public static String worldDimension() {
        return world == null ? null : worldDim;
    }

    /**
     * The world the observers (mobs, chests, ores, ponds, spawns, regions ...) record into: the overworld's three worlds only, never a
     * dungeon (those keep their tiles and points of interest, nothing else, so the old files are never touched).
     */
    public static String observedWorld() {
        return MapWorld.observed(world) ? world : null;
    }

    /**
     * The world the spawn observer records into: {@link #observedWorld()} plus the dungeon the player is in (a dungeon's own key, so its
     * spawns never reach andalucia or avalon-city). Only while the world was resolved in the dimension the player is in now.
     */
    public static String spawnWorld() {
        String w = world;
        if (w == null || !MapWorld.spawnObserved(w)) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().identifier().toString().equals(worldDim)) return null;
        return w;
    }

    /**
     * The guild village the player is in ({@code village-<slug>}), or null: the world was resolved in the dimension the player is in now, so the
     * building observer never files an NPC under a village the player has left.
     */
    public static String villageWorld() {
        String w = world;
        if (w == null || !MapWorld.isVillage(w)) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().identifier().toString().equals(worldDim)) return null;
        return w;
    }

    /** Whether the player counts as underground (settled over {@link UndergroundTracker#HOLD_TICKS} ticks). */
    public static boolean underground() {
        return MapLayers.undergroundIn(UNDERGROUND.underground(), drawWorld());
    }

    /** Band of the player's eyes, floor(y / 16) (updated every tick). */
    public static int playerBand() {
        return playerBand;
    }

    /** Raw underground reading: no sky light at the eyes, or hardly any well below the surface (a ceiling). */
    private static boolean rawUnderground(Minecraft mc) {
        BlockPos eye = BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        int sky = mc.level.getBrightness(LightLayer.SKY, eye);
        if (sky == 0) return true;
        return sky <= 4 && eye.getY() < mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, eye.getX(), eye.getZ()) - 4;
    }

    /**
     * A chunk finished loading: queue it and its southern and eastern neighbours for a scan. "Pause world sampling": no
     * new chunk scans (resuming queues the area round you again).
     */
    public static void onChunkLoaded(ClientLevel level, int x, int z) {
        if (!AdvancedMapSettings.sampling()) return;
        ChunkScanner.enqueue(x, z);
        // The chunk south of a freshly loaded one gets its first-row shading from it.
        if (level.getChunkSource().getChunk(x, z + 1, ChunkStatus.FULL, false) != null) ChunkScanner.enqueue(x, z + 1);
        // ... and the one east of it gets its first-column shading from this one (a surface scan is complete only
        // with both neighbours)
        if (level.getChunkSource().getChunk(x + 1, z, ChunkStatus.FULL, false) != null) ChunkScanner.enqueue(x + 1, z);
    }

    public static void tick(Minecraft mc) {
        if (live == null) return;
        long now = System.currentTimeMillis();
        live.tick(now);
        MapPacks.tick();
        ScanStore.tick(now);
        OreLayer.tick(now);
        if (GUARD.observe(mc.level, now)) {
            world = null; // new level: the old world says nothing about this one until a fresh region tab names it
            ChunkScanner.clear(); // ... and what was queued or held back (surface, cave, pending tiles) belongs
            // to the old level
            havePos = false;
            UNDERGROUND.reset();
        }
        PlaceLayers.tickBeacons(mc, world, worldDim);
        if (mc.level == null || mc.player == null) {
            drawFallback = null;
            inOverworld = false;
            return;
        }
        String dimNow = mc.level.dimension().identifier().toString();
        inOverworld = DrWorlds.OVERWORLD.equals(dimNow);
        drawFallback = MapWorld.drawFallback(world, dimNow, GUARD.sinceChange(now), mc.player.getX(), mc.player.getZ());
        playerBand = MapLayers.bandOf(Mth.floor(mc.player.getEyeY()));
        UNDERGROUND.update(rawUnderground(mc));
        SessionLocation.Tab p = SessionLocation.tab();
        String area = p != null && now - SessionLocation.tabAt() <= TAB_FRESH_MS
                ? GUARD.trustedArea(p.area(), SessionLocation.tabAt())
                : null;
        String dim = mc.level.dimension().identifier().toString();
        if (!dim.equals(lastDim)) {
            lastDim = dim;
            dimSinceMs = now;
        }
        SessionLocation.Tab tab = p != null && area != null ? p : null;
        double x = mc.player.getX(), z = mc.player.getZ();
        String w = MapWorld.resolve(
                dim,
                area,
                tab == null ? null : tab.region(),
                SharedDungeon.chatDungeon(dimSinceMs),
                conquestName(now),
                world,
                x,
                z);
        if (havePos && Math.hypot(x - lastX, z - lastZ) > TELEPORT_BLOCKS) holdUntilMs = now + HOLD_MS;
        lastX = x;
        lastZ = z;
        havePos = true;
        if (now < holdUntilMs) return;
        boolean sampling = AdvancedMapSettings.sampling();
        if (!sampling) {
            if (!Objects.equals(w, world)) {
                world = w;
                worldDim = dim;
            } // the world is still followed (the maps draw it), but nothing is queued or scanned
            wasPaused = true;
            CaveScanner.setContext(false, playerBand);
            caveWasOn = false;
            return;
        }
        if (wasPaused) { // sampling resumed: the chunks that loaded while it was paused were never queued
            wasPaused = false;
            if (world != null)
                ChunkScanner.enqueueAround(
                        mc.level, mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4, REQUEUE_RADIUS);
        }
        if (!Objects.equals(w, world)) {
            if (MapWorld.isDungeon(w)) DungeonWorlds.seen(w, dungeonName(tab));
            else if (MapWorld.isConquest(w)) DungeonWorlds.seen(w, conquestName(now));
            else if (MapWorld.isVillage(w)) DungeonWorlds.seen(w, tab == null ? null : tab.region());
            if (world != null)
                ChunkScanner
                        .clear(); // switching worlds: queued ground belongs to the old one; from unknown the queue is
            // kept
            world = w;
            worldDim = dim;
            caveWasOn = false; // the underground queue was cleared with the surface one: queue the area again
            if (w != null)
                ChunkScanner.enqueueAround(
                        mc.level, mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4, REQUEUE_RADIUS);
        }
        if (world == null) {
            CaveScanner.setContext(false, playerBand);
            caveWasOn = false;
            if (!DrWorlds.OVERWORLD.equals(dim))
                ChunkScanner.clear(); // (a dungeon whose name is not known yet queues nothing; the area is queued again
            // once it is)
            return; // overworld, tab not seen yet: keep the queue
        }
        boolean caveOn = CaveMode.parse(MapSettings.MAP_CAVES.get())
                .scanUnderground(MapLayers.undergroundIn(UNDERGROUND.underground(), world), world);
        CaveScanner.setContext(caveOn, playerBand);
        if (caveOn && (!caveWasOn || Math.abs(playerBand - lastScanBand) >= REBAND_BANDS)) {
            lastScanBand = playerBand;
            CaveScanner.enqueueAround(mc.level, mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4, UNDER_RADIUS);
        }
        caveWasOn = caveOn;
        SCAN_BUDGET.setBudget(ChunkScanner.budgetNanos());
        if (SCAN_BUDGET.mayRun()) { // a tick that overran pays back by skipping the next ones: the average stays at
            // map.scan.budgetMs
            long t0 = System.nanoTime();
            ChunkScanner.process(mc.level, world, live);
            SCAN_BUDGET.spent(System.nanoTime() - t0);
        }
        OreScanner.flushWakes(); // after the queue loops: wake-ups queued during them would break their iterators
    }

    /** The running conquest's name from the event tracker (boss bar / tab header), or null. */
    private static String conquestName(long now) {
        Conquest.State c = Conquest.live().state(now);
        return c == null ? null : c.name();
    }

    /** The dungeon's name as the tab or chat gave it (for the label). */
    private static String dungeonName(SessionLocation.Tab tab) {
        if (tab != null && "dungeon".equalsIgnoreCase(String.valueOf(tab.area()).trim()) && tab.region() != null)
            return tab.region();
        return DungeonTiers.canonical(SharedDungeon.chatDungeon(dimSinceMs));
    }

    public static void onDisconnect() {
        MapPacks.onDisconnect();
        // Painted and development regions first: nothing below clears them, but a quit right after leaving must not
        // wait for the debounce.
        RegionLayer.saveAll();
        RouteLayer.saveAll();
        ChunkScanner.clear();
        drawFallback = null;
        world = null; // (the guard also notices the level going away; this covers the title screen with no tick)
        havePos = false;
        ChunkBlockCache.clear();
        caveWasOn = false;
        PlaceLayers.saveVillages();
        OreLayer.saveAll();
        ScanStore.saveAll(true);
        ScanStore.clear();
        if (live != null) live.saveAll();
        if (liveTextures != null) liveTextures.clear();
    }

    private MapModule() {}
}
