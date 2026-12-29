package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.feature.map.ChunkScanner;
import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.ScanStore;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import com.drtheory.companion.feature.maptools.export.PackExport;
import com.drtheory.companion.platform.session.Session;
import net.minecraft.client.Minecraft;

/**
 * The two map tools behind the "Map tools on the map screen" advanced setting: export the map pack and rescan the chunks around you. Their buttons
 * are in the menu row ({@link MapMenus}); the actions are here.
 */
final class MapTools {

    /** "Show sources" (a debug view that colours each map pixel by where it came from): remembered while the game runs; its button is one of the tools. */
    private static boolean showSources;

    /** Whether the tile-source overlay (and its legend) is on. */
    static boolean showSources() {
        return showSources;
    }

    static void toggleShowSources() {
        showSources = !showSources;
    }

    /**
     * Asks for the pack's version, then builds the map pack from the live tiles (and the current pack for what is not live) and the
     * observation files, in the background ({@link #export(String)}).
     */
    static void export() {
        Minecraft mc = Minecraft.getInstance();
        MapPack pack = MapPacks.pack();
        String suggestion = pack == null ? "" : pack.packVersion();
        PackVersionScreen.open(mc.gui.screen(), suggestion, MapTools::export);
    }

    /** Builds the pack with {@code packVersion} written into its {@code pack.json}. */
    static void export(String packVersion) {
        if (PackExport.startExport(DungeonWorlds.exportable(), packVersion) == null) {
            Session.chat("§eNothing to export: no live map tiles and no map pack, or an export is already running.");
        } else {
            Session.chat("§7Building the map pack in the background…");
        }
    }

    /** Marks the 5x5 chunks around the player as not scanned and queues them again. */
    static void rescan() {
        Minecraft mc = Minecraft.getInstance();
        String world = MapModule.world();
        if (mc.player == null || mc.level == null || world == null) {
            Session.chat("§eRescan needs you in a mapped world.");
            return;
        }
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
        int n = ScanStore.rescanHere(world, pcx, pcz, 2);
        ChunkScanner.enqueueAround(mc.level, pcx, pcz, 2);
        Session.chat("§aRescanning the chunks around you §7(" + n + " were marked as scanned).");
    }

    private MapTools() {}
}
