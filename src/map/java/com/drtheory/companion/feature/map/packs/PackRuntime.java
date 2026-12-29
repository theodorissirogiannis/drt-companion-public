package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.api.v0.MapPackSources;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.LogTag;
import com.drtheory.companion.core.io.Workers;
import com.drtheory.companion.feature.map.TileTextures;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import com.drtheory.companion.platform.session.Session;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

/**
 * The map pack as the map module runs it: the resources source registered at start, the pack opened (again) from the active
 * sources, its GPU textures and the notice lines that follow it. The player jar reads a pack from the DRT Companion Map jar only
 * ({@link ResourcePackSource}); the maptools dev jar adds the zip in the config folder as a source of its own.
 */
public final class PackRuntime {

    /** The old pack file in the config folder: read by the maptools dev jar only. */
    public static final String PACK_FILE = "drt-map-pack.zip";

    /** Pack tiles kept in memory (1 MB each) and as GPU textures. */
    private static final int MAX_PACK_TILES = 64;

    private static final int MAX_GPU_TEXTURES = 64;

    private static ExecutorService packIo;
    private static ServiceRef<MapPackSources> packSources;
    private static TileTextures packTextures;

    /** The sources already reported unreadable this session: a source is reported once, not on every reload. */
    private static final Set<Id> REPORTED_SOURCES = ConcurrentHashMap.newKeySet();

    /** The resource manager of the last resource reload; null before the first one. */
    private static volatile ResourceManager resources;

    private PackRuntime() {}

    /** At registration: the resources source, the source service, the resource reload and the pack notices. */
    public static void register(ModuleContext ctx) {
        ctx.mapPacks().source(BuiltInPackSources.RESOURCES_ORDER, BuiltInPackSources.resources(() -> resources));
        packSources = ctx.services().ref(MapPackSources.class);
        ctx.lifecycle().onResourceReload("map_pack", PackRuntime::onResourcesReloaded);
        MapPackNotice.register(ctx);
    }

    /** Opens the pack once the game's data folder is known. */
    public static void start() {
        packIo = Workers.register("drt-map-pack-io", "map", Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "drt-map-pack-io");
            t.setDaemon(true);
            return t;
        }));
        packTextures = new TileTextures("pack", MAX_GPU_TEXTURES);
        reload();
    }

    /** On leaving a world. */
    public static void onDisconnect() {
        REPORTED_SOURCES.clear();
        if (packTextures != null) packTextures.clear();
    }

    /** Every tick: lets finished tile loads be evicted again. */
    public static void tick() {
        MapPack pk = pack();
        if (pk != null) pk.tick();
    }

    /** Closes the pack at shutdown. */
    public static void stop() {
        MapPack pk = pack();
        if (pk != null) pk.close();
    }

    /** The map pack, or null when no source holds one. */
    public static MapPack pack() {
        return PackLayer.current();
    }

    public static TileTextures textures() {
        return packTextures;
    }

    /** {@code <config dir>/drt-map-pack.zip}. */
    public static Path zipPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(PACK_FILE);
    }

    /**
     * Opens the map pack again and makes it the current one: the first active pack source that holds a pack
     * ({@code drtcompanion:map/pack_source}: the zip of the maptools dev jar when that file exists, then the resources of the Map
     * jar when they hold a tile, then the sources other modules contribute). The tiles read from the new pack and every observer
     * merges its data in again ({@link PackLayer#generation}). A source that cannot be read keeps the pack that is loaded and is
     * reported once; no source holding a pack removes it. Returns whether the loaded pack changed.
     */
    public static boolean reload() {
        if (packIo == null) return false;
        MapPack old = pack();
        PackLoader.Result found = PackLoader.load(activeSources(), packIo, MAX_PACK_TILES, REPORTED_SOURCES);
        if (found.failed()) return false; // unreadable (still being copied?): keep what is loaded
        PackStore fresh = found.store();
        MapPackSource from = found.from();
        if (fresh == null && old == null) return false;
        PackLayer.attach(fresh);
        if (fresh != null) PackImport.record(importFile(), fresh.meta(), System.currentTimeMillis());
        if (packTextures != null) packTextures.clear();
        if (old != null) old.close();
        LoggerFactory.getLogger("DRT Companion map")
                .info(
                        LogTag.MAP + "Map pack {}: {}",
                        from == null ? "none" : from.id(),
                        fresh == null ? "removed" : fresh.worlds() + " world(s)");
        return true;
    }

    /** The active sources, in order. */
    static List<MapPackSource> activeSources() {
        MapPackSources all = packSources == null ? null : packSources.find();
        return all == null ? List.of() : all.active();
    }

    /** A resource reload finished (at start, after a resource pack change, F3+T): reads the pack again from the new resources. */
    private static void onResourcesReloaded(ResourceManager rm) {
        resources = rm;
        if (packIo != null) reload();
    }

    /** {@code drt-companion/map/pack-import.json}: the pack last imported ({@link PackImport}); null before the session folder is known. */
    private static Path importFile() {
        return Session.baseDir() == null
                ? null
                : Session.baseDir().toPath().resolve("map").resolve("pack-import.json");
    }

    // ---- the notice lines

    private static MapPack noticePack;
    private static String noticeText, noticeBanner, noticeBannerTip;
    private static boolean noticeDone;
    private static long noticeAt;

    /** The player's own tiles grow while they play: the folder check runs again after this long. */
    private static final long NOTICE_RECHECK_MS = 10_000L;

    /** The line that tells the player about the pack ({@link PackCheck#notice}: missing, or lacking folders), or null when it is complete. */
    public static String notice() {
        refreshNotice();
        return noticeText;
    }

    /** The short line of the map screen's banner ({@link PackCheck#banner}), or null when the pack is complete. */
    public static String banner() {
        refreshNotice();
        return noticeBanner;
    }

    /** The hover text of the banner: the missing areas by display name, or null when the pack is complete. */
    public static String bannerTip() {
        refreshNotice();
        return noticeBannerTip;
    }

    /** The notice texts follow the loaded pack (computed again only when the pack changed). */
    private static synchronized void refreshNotice() {
        MapPack pk = pack();
        long now = System.currentTimeMillis();
        if (noticeDone && pk == noticePack && now - noticeAt < NOTICE_RECHECK_MS) return;
        noticePack = pk;
        noticeDone = true;
        noticeAt = now;
        Path liveRoot = Session.baseDir() == null
                ? null
                : Session.baseDir().toPath().resolve("map").resolve("live");
        List<String> missing = liveRoot == null ? List.of() : PackCheck.missing(liveRoot, pk);
        String version = pk == null ? "" : pk.packVersion();
        PackImport last = PackImport.read(importFile());
        noticeText = PackCheck.notice(pk != null, version, missing, last == null ? null : last.packVersion());
        noticeBanner = PackCheck.banner(pk != null, version, missing);
        noticeBannerTip = missing.isEmpty() ? null : PackCheck.bannerTip(missing);
    }

    /** Whether a source with the zip's id is active (the maptools dev jar reads the zip). */
    static boolean zipIsRead() {
        for (MapPackSource s : activeSources()) if (BuiltInPackSources.ZIP_ID.equals(s.id())) return true;
        return false;
    }

    /** Whether the old {@code config/drt-map-pack.zip} is present. */
    static boolean zipExists() {
        return Files.isRegularFile(zipPath());
    }
}
