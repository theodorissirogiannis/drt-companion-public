package com.drtheory.companion.feature.maptools.export;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.ores.OreTracker;
import com.drtheory.companion.feature.map.packs.PackMeta;
import com.drtheory.companion.feature.map.packs.api.MapPack;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.platform.session.Session;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The maintainer's map pack export (the Export button of the map tools): starts {@link MapPackExporter} on the live tiles and the
 * observation files, keeps the running {@link MapPackExporter.Progress} and reports the result in the chat. Main thread.
 */
public final class PackExport {

    private static MapPackExporter.Progress export;
    private static MapPackExporter.Progress exportToReport;

    /** The running export (null when none was started); finished ones stay until the next start. */
    public static MapPackExporter.Progress export() {
        return export != null && !export.finished ? export : null;
    }

    /** The export folder: {@code drt-companion/map/export}. */
    public static Path exportDir() {
        return mapDir().resolve("export");
    }

    /** {@code drt-companion/map}. */
    private static Path mapDir() {
        return DataDirs.of(DataLayout.MAP).toPath();
    }

    /** As {@link #startExport(List, String)} without a pack version. */
    public static MapPackExporter.Progress startExport(List<String> requested) {
        return startExport(requested, "");
    }

    /**
     * Starts an export of the live tiles (flushed to disk first, on the export thread) and the observation files of the worlds, with the
     * current pack filling every tile the live map lacks. No capture is needed. Returns the progress, or null when one is running or there
     * is nothing to export. {@code packVersion} (a {@link PackMeta#cleanVersion} text, or empty) is written into the pack's {@code pack.json}.
     */
    public static MapPackExporter.Progress startExport(List<String> requested, String packVersion) {
        List<String> worlds = requested.stream().filter(MapWorld::isExportable).toList(); // never a guild village
        TileStore live = MapModule.live();
        if (DataDirs.of(DataLayout.MAP) == null || live == null || export() != null) return null;
        Path observations = mapDir().resolve("observations");
        for (String w : worlds) { // the export reads the observation files: make them current first
            OreTracker.save(w);
            Observations.saveAll(w);
        }
        live.saveAll();
        MapPack pack = MapPacks.pack();
        List<MapPackExporter.Choice> choices =
                MapPackExporter.choose(worlds, live.root(), pack == null ? Set.of() : packWorlds(pack), observations);
        if (choices.isEmpty()) return null;
        export = MapPackExporter.start(
                choices,
                pack,
                exportDir(),
                LocalDate.now(),
                ModVersion.VERSION,
                observations,
                live::drain,
                packVersion);
        exportToReport = export;
        return export;
    }

    /** The worlds the pack has: those with tiles and those with observation files only (a dungeon whose points came in a pack): all re-export. */
    private static Set<String> packWorlds(MapPack pack) {
        Set<String> w = new HashSet<>(pack.worlds());
        w.addAll(pack.observationWorlds());
        return w;
    }

    /** Every tick: tells the chat when the export that was started has finished. */
    public static void reportExport() {
        MapPackExporter.Progress p = exportToReport;
        if (p == null || !p.finished) return;
        exportToReport = null;
        if (p.error != null) {
            Session.chat("§cMap pack export failed: §f" + p.error);
        } else {
            Session.chat(
                    "§aMap pack written (" + p.done + " tiles): §f" + p.result + "§7. Copy it to §f"
                            + MapPacks.zipPath()
                            + "§7 (a running game loads it within seconds; replacing an older one needs the game closed on Windows) and attach it to the release.");
        }
    }

    private PackExport() {}
}
