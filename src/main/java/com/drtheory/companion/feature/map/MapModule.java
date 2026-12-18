package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.feature.event.Conquest;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.map.obs.Beacons;
import com.drtheory.companion.feature.map.obs.OreTracker;
import com.drtheory.companion.feature.map.obs.PackLayer;
import com.drtheory.companion.feature.map.obs.RegionDevStore;
import com.drtheory.companion.feature.map.obs.RegionPaintStore;
import com.drtheory.companion.feature.map.obs.RouteStore;
import com.drtheory.companion.feature.map.obs.VillageBuildings;
import com.drtheory.companion.platform.session.Session;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.LoggerFactory;

/**
 * Wires the map module into the mod: the live tile store ({@code drt-companion/map/live}), its GPU textures, the chunk
 * scanner and the world the player is in ({@link MapWorld}), plus the read-only map pack ({@link #pack()}); the screen
 * shows capture over pack over live ({@link MapSource}).
 * <p>
 * Tick: resolve the world from the dimension and DR's region tab; no world = nothing is scanned (queued chunks are kept
 * while the player is in the overworld, so the ground loaded before the tab showed is still filed once it does).
 * {@link LevelGuard}: a new client level (join, shard switch, respawn, disconnect) resets the world to unknown, and it
 * only resolves again from a region tab drawn after that change. When the world changes, every loaded chunk near the player is queued again. A position jump of more than 64 blocks in
 * one tick (teleport; Avalon is entered by one) pauses scanning for 3 s so the region tab can catch up before new ground
 * is filed under the old world.
 * <p>
 * Clean capture ({@link Captures}, {@link CaptureScanner}): while a capture of the current world is active its queue is
 * drained after the live one with its own budget, whatever the cave setting says.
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

    /** The map pack: {@code <config dir>/drt-map-pack.zip}, read-only, loaded at start when it exists. */
    public static final String PACK_FILE = "drt-map-pack.zip";
    /** Pack tiles kept in memory (1 MB each) and as GPU textures. */
    private static final int MAX_PACK_TILES = 64;

    private static final long PACK_WATCH_MS = 2000L;
    private static long packStamp, packSeen, lastPackCheck;

    private static TileStore live;
    private static TileTextures liveTextures;
    private static ExecutorService packIo;
    private static TileTextures packTextures, captureTextures;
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
    /** Shared by the live surface / cave scan and the capture scan. */
    private static final ScanBudget SCAN_BUDGET = new ScanBudget(ChunkScanner.budgetNanos());
    /** The capture's own budget (map.scan.captureBudgetMs), on top of the live one: a capture is not starved by the live scan. */
    private static final ScanBudget CAPTURE_BUDGET = new ScanBudget(captureBudgetNanos());

    public static long captureBudgetNanos() {
        return Math.max(1, Settings.MAP_SCAN_CAPTURE_BUDGET_MS.get()) * 1_000_000L;
    }

    public static void init() {
        Path root = Session.baseDir().toPath().resolve("map").resolve("live");
        ExecutorService io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "drt-map-io");
            t.setDaemon(true);
            return t;
        });
        live = new TileStore(root, io, MAX_CPU_TILES);
        liveTextures = new TileTextures("live", MAX_GPU_TEXTURES);
        Path packFile = FabricLoader.getInstance().getConfigDir().resolve(PACK_FILE);
        packIo = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "drt-map-pack-io");
            t.setDaemon(true);
            return t;
        });
        ExecutorService captureIo = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "drt-map-capture-io");
            t.setDaemon(true);
            return t;
        });
        captureTextures = new TileTextures("capture", MAX_GPU_TEXTURES);
        Path mapDir = Session.baseDir().toPath().resolve("map");
        Captures.init(mapDir.resolve("captures"), mapDir.resolve("observations"), captureIo, captureTextures);
        packTextures = new TileTextures("pack", MAX_GPU_TEXTURES);
        reloadPack();
        packStamp = stampOf(packFile);
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(
                        Identifier.fromNamespaceAndPath("drtcompanion", "map_pack"),
                        (ResourceManagerReloadListener) MapModule::onResourcesReloaded);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> onDisconnect());
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            RegionPaintStore.saveAll();
            RegionDevStore.saveAll();
            RouteStore.saveAll();
            live.close();
            if (pack() != null) pack().close();
            Captures.close();
            VillageBuildings.saveAll();
            OreTracker.saveAll();
            ScanStore.saveAll(true);
        });
    }

    /** Queue lengths for the perf row (JSON object). */
    public static String perfQueues() {
        return "{\"surface\":" + ChunkScanner.queued() + ",\"cave\":" + CaveScanner.queued() + ",\"capture\":"
                + CaptureScanner.queued() + ",\"tilesCached\":" + (live == null ? 0 : live.cachedCount()) + "}";
    }

    public static TileStore live() {
        return live;
    }

    public static TileTextures liveTextures() {
        return liveTextures;
    }

    /** The map pack, or null when {@code config/drt-map-pack.zip} is absent or unreadable. */
    public static PackStore pack() {
        return PackLayer.current();
    }

    /**
     * Opens the map pack again and makes it the current one: {@code config/drt-map-pack.zip} when that file exists (an explicit file
     * wins), otherwise the pack of the game's resources ({@link PackStore#openResources}; the "DRT Companion Map" mod or a resource
     * pack), when it has any tile. The tiles read from the new pack and every observer merges its data in again
     * ({@link PackLayer#generation}). An unreadable zip keeps the pack that is loaded; no zip and no resource pack removes it.
     * Returns whether the loaded pack changed.
     */
    public static boolean reloadPack() {
        Path file = packPath();
        PackStore old = pack();
        boolean zip = Files.isRegularFile(file);
        PackStore fresh = zip
                ? PackStore.open(file, packIo, MAX_PACK_TILES)
                : PackStore.openResources(resources, packIo, MAX_PACK_TILES);
        if (fresh == null && zip) return false; // unreadable (still being copied?): keep what is loaded
        if (fresh == null && old == null) return false;
        PackLayer.attach(fresh);
        if (fresh != null) PackImport.record(importFile(), fresh.meta(), System.currentTimeMillis());
        if (packTextures != null) packTextures.clear();
        if (old != null) old.close();
        LoggerFactory.getLogger("DRT Companion map")
                .info(
                        "Map pack {}: {}",
                        zip ? file : "from the game's resources",
                        fresh == null ? "removed" : fresh.worlds() + " world(s)");
        return true;
    }

    /** The resource manager of the last resource reload; null before the first one. */
    private static volatile ResourceManager resources;

    /**
     * A resource reload finished (at start, after a resource pack change, F3+T): reads the map pack from the new resources. A zip in
     * the config folder wins and does not depend on them, so it stays as it is.
     */
    private static void onResourcesReloaded(ResourceManager rm) {
        resources = rm;
        if (packIo != null && !Files.isRegularFile(packPath())) reloadPack();
    }

    /** {@code drt-companion/map/pack-import.json}: the pack last imported ({@link PackImport}); null before the session folder is known. */
    private static Path importFile() {
        return Session.baseDir() == null
                ? null
                : Session.baseDir().toPath().resolve("map").resolve("pack-import.json");
    }

    private static PackStore noticePack;
    private static String noticeText, noticeBanner, noticeBannerTip;

    /** The line that tells the player about the pack ({@link PackCheck#notice}: missing, or lacking folders), or null when it is complete. */
    public static String packNotice() {
        refreshNotice();
        return noticeText;
    }

    /** The short line of the map screen's banner ({@link PackCheck#banner}), or null when the pack is complete. */
    public static String packBanner() {
        refreshNotice();
        return noticeBanner;
    }

    /** The hover text of the banner: the missing areas by display name, or null when the pack is complete. */
    public static String packBannerTip() {
        refreshNotice();
        return noticeBannerTip;
    }

    /** The notice texts follow the loaded pack (computed again only when the pack changed). */
    private static synchronized void refreshNotice() {
        PackStore pk = pack();
        long now = System.currentTimeMillis();
        if (noticeDone && pk == noticePack && now - noticeAt < NOTICE_RECHECK_MS) return;
        noticePack = pk;
        noticeDone = true;
        noticeAt = now;
        Path liveRoot = Session.baseDir() == null
                ? null
                : Session.baseDir().toPath().resolve("map").resolve("live");
        List<String> missing = liveRoot == null ? List.of() : PackCheck.missing(liveRoot, pk);
        String version = pk == null || pk.meta() == null ? "" : pk.meta().packVersion();
        PackImport last = PackImport.read(importFile());
        noticeText = PackCheck.notice(pk != null, version, missing, last == null ? null : last.packVersion());
        noticeBanner = PackCheck.banner(pk != null, version, missing);
        noticeBannerTip = missing.isEmpty() ? null : PackCheck.bannerTip(missing);
    }

    private static boolean noticeDone;
    private static long noticeAt;
    /** The player's own tiles grow while they play: the folder check runs again after this long. */
    private static final long NOTICE_RECHECK_MS = 10_000L;

    /** The pack file's size and modified time as one number (0 = no file). */
    private static long stampOf(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() * 31 + Files.size(file) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    /**
     * Reloads the pack when the file changed (dropped in by a player, or replaced): checked every {@value #PACK_WATCH_MS} ms, and only
     * once the file has stayed the same for two checks, so a copy in progress is not read half-written.
     */
    private static void watchPack(long now) {
        if (now - lastPackCheck < PACK_WATCH_MS) return;
        lastPackCheck = now;
        long stamp = stampOf(packPath());
        if (stamp == packStamp) {
            packSeen = stamp;
            return;
        }
        if (stamp != packSeen) {
            packSeen = stamp;
            return;
        } // changed since the last check: wait for it to settle
        packStamp = stamp;
        reloadPack();
    }

    public static TileTextures packTextures() {
        return packTextures;
    }

    public static TileTextures captureTextures() {
        return captureTextures;
    }

    /** Where the map pack is looked for. */
    public static Path packPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(PACK_FILE);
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
        PackStore pk = pack();
        if (pk != null) pk.tick();
        watchPack(now);
        Captures.tick(now);
        ScanStore.tick(now);
        OreTracker.tick(now);
        if (GUARD.observe(mc.level, now)) {
            world = null; // new level: the old world says nothing about this one until a fresh region tab names it
            ChunkScanner
                    .clear(); // ... and what was queued or held back (surface, cave, pending tiles, captures) belongs
            // to the old level
            havePos = false;
            UNDERGROUND.reset();
        }
        Beacons.tick(mc, world, worldDim);
        if (mc.level == null || mc.player == null) {
            drawFallback = null;
            inOverworld = false;
            return;
        }
        String dimNow = mc.level.dimension().identifier().toString();
        inOverworld = MapWorld.OVERWORLD.equals(dimNow);
        drawFallback = MapWorld.drawFallback(world, dimNow, GUARD.sinceChange(now), mc.player.getX(), mc.player.getZ());
        playerBand = MapLayers.bandOf(Mth.floor(mc.player.getEyeY()));
        UNDERGROUND.update(rawUnderground(mc));
        BossBars.readRegionTab(
                mc, now); // from the boss bars themselves: no HUD setting or screen decides whether the tab is seen
        BossBars.Tab p = BossBars.regionTab();
        String area = p != null && now - BossBars.regionTabAt() <= TAB_FRESH_MS
                ? GUARD.trustedArea(p.area(), BossBars.regionTabAt())
                : null;
        String dim = mc.level.dimension().identifier().toString();
        if (!dim.equals(lastDim)) {
            lastDim = dim;
            dimSinceMs = now;
        }
        BossBars.Tab tab = p != null && area != null ? p : null;
        double x = mc.player.getX(), z = mc.player.getZ();
        String w = MapWorld.resolve(
                dim,
                area,
                tab == null ? null : tab.region(),
                MapWorld.chatDungeon(dimSinceMs),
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
            if (!MapWorld.OVERWORLD.equals(dim))
                ChunkScanner.clear(); // (a dungeon whose name is not known yet queues nothing; the area is queued again
            // once it is)
            return; // overworld, tab not seen yet: keep the queue
        }
        boolean caveOn = CaveMode.parse(Settings.MAP_CAVES.get())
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
            ChunkScanner.process(
                    mc.level, world,
                    live); // (while a capture is active it drains its queues: the capture scans those chunks)
            SCAN_BUDGET.spent(System.nanoTime() - t0);
        }
        CaptureSession cap = Captures.active(world);
        if (cap != null && cap.consumeRequeue())
            CaptureScanner.enqueueAround(
                    mc.level, mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4, REQUEUE_RADIUS);
        CAPTURE_BUDGET.setBudget(captureBudgetNanos());
        if (CAPTURE_BUDGET.mayRun()) { // the same debt rule, with its own budget
            long c0 = System.nanoTime();
            CaptureScanner.process(mc.level, world, live, CAPTURE_BUDGET.budget());
            if (cap != null) {
                MapPerf.record(MapPerf.Sub.CAPTURE, System.nanoTime() - c0);
                CAPTURE_BUDGET.spent(System.nanoTime() - c0);
            }
        }
        OreScanner.flushWakes(); // after the queue loops: wake-ups queued during them would break their iterators
    }

    /** The running conquest's name from the event tracker (boss bar / tab header), or null. */
    private static String conquestName(long now) {
        Conquest.State c = Conquest.live().state(now);
        return c == null ? null : c.name();
    }

    /** The dungeon's name as the tab or chat gave it (for the label). */
    private static String dungeonName(BossBars.Tab tab) {
        if (tab != null && "dungeon".equalsIgnoreCase(String.valueOf(tab.area()).trim()) && tab.region() != null)
            return tab.region();
        return DungeonTiers.canonical(MapWorld.chatDungeon(dimSinceMs));
    }

    private static void onDisconnect() {
        // Painted and development regions first: nothing below clears them, but a quit right after leaving must not
        // wait for the debounce.
        RegionPaintStore.saveAll();
        RegionDevStore.saveAll();
        RouteStore.saveAll();
        ChunkScanner.clear();
        drawFallback = null;
        world = null; // (the guard also notices the level going away; this covers the title screen with no tick)
        havePos = false;
        ChunkBlockCache.clear();
        caveWasOn = false;
        Captures.onDisconnect();
        VillageBuildings.saveAll();
        OreTracker.saveAll();
        ScanStore.saveAll(true);
        ScanStore.clear();
        if (live != null) live.saveAll();
        if (liveTextures != null) liveTextures.clear();
        if (packTextures != null) packTextures.clear();
        if (captureTextures != null) captureTextures.clear();
    }

    private MapModule() {}
}
