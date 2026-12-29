package com.drtheory.companion.feature.map.packs.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.TileTextures;
import com.drtheory.companion.feature.map.packs.PackRuntime;

/** What the rest of the map (and the maptools dev jar) uses of the map packs: the loaded pack, its reload and the notice lines. */
public final class MapPacks {

    /** The id of the zip source the maptools dev jar contributes at {@link #ZIP_ORDER}. */
    public static final Id ZIP_ID = Id.of("map", "pack_source", "zip");

    /** The zip source's position: an explicit file wins over the Map jar's resources. */
    public static final int ZIP_ORDER = 100;

    private MapPacks() {}

    /** At registration: the Map jar's resources source, the resource reload and the pack notices. */
    public static void register(ModuleContext ctx) {
        PackRuntime.register(ctx);
    }

    /** Opens the pack once the game's data folder is known. */
    public static void start() {
        PackRuntime.start();
    }

    /** Every tick. */
    public static void tick() {
        PackRuntime.tick();
    }

    /** At shutdown. */
    public static void stop() {
        PackRuntime.stop();
    }

    /** The loaded pack, or null when no source holds one. */
    public static MapPack pack() {
        return PackRuntime.pack();
    }

    /** The GPU textures of the pack's tiles. */
    public static TileTextures textures() {
        return PackRuntime.textures();
    }

    /** On leaving a world: the unreadable-source reports start over and the pack's textures are dropped. */
    public static void onDisconnect() {
        PackRuntime.onDisconnect();
    }

    /** Opens the pack again from the active sources; whether the loaded pack changed. */
    public static boolean reload() {
        return PackRuntime.reload();
    }

    /** {@code <config dir>/drt-map-pack.zip}. */
    public static java.nio.file.Path zipPath() {
        return PackRuntime.zipPath();
    }

    /** The pack notice (missing or incomplete), or null when the pack is complete. */
    public static String notice() {
        return PackRuntime.notice();
    }

    /** The map screen's banner line, or null. */
    public static String banner() {
        return PackRuntime.banner();
    }

    /** The banner's hover text, or null. */
    public static String bannerTip() {
        return PackRuntime.bannerTip();
    }
}
