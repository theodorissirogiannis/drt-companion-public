package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.feature.map.obs.api.ObsSteps;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Which {@code regions.jsonl} rows belong in a map world's region data. A row carries the dimension it was taken in ({@code dim});
 * Andalucia / Avalon City live in the overworld only, so a row from a dungeon or rift instance ("Cyrene Plains" seen inside a
 * dungeon, written one tick after the dimension change) is stale and is dropped. Rows without a {@code dim} are kept.
 */
public final class RegionRows {

    /** False for a {@code region_sample} row taken outside the overworld; true for anything else (including broken lines, left alone). */
    public static boolean keep(String line) {
        if (line == null
                || line.indexOf("region_sample") < 0
                || (line.indexOf("\"dim\"") < 0 && line.indexOf("\"area\"") < 0)) return true;
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            if (o.has("area")
                    && !o.get("area").isJsonNull()
                    && MapWorld.isInstanceArea(o.get("area").getAsString())) return false;
            if (!o.has("dim") || o.get("dim").isJsonNull()) return true;
            return DrWorlds.OVERWORLD.equals(o.get("dim").getAsString());
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * Removes the stale rows from the file (only those; every other line stays byte for byte), through a temp file and move, keeping the
     * old file as {@code .bak} first. Returns how many rows were removed; 0 leaves the file untouched.
     */
    public static int purge(File f) {
        int[] dropped = {0};
        Jsonl.rewrite(f, lines -> {
            List<String> kept = new ArrayList<>(lines.size());
            for (String l : lines) if (keep(l)) kept.add(l);
            dropped[0] = lines.size() - kept.size();
            if (dropped[0] > 0) AtomicFiles.keepBackup(f);
            return kept;
        });
        return dropped[0];
    }

    /** Bump when the rules of {@link #keep} change: the marker file of an older rule set does not stop the new purge. */
    public static final String MARKER = "regions-purged-2.done";

    /**
     * {@link #purge} at most once per file ever: a marker file next to it records that the file was cleaned with these rules (the file is
     * megabytes long and this runs on the main thread). New rows are filtered at write time, so nothing leaks back in.
     */
    public static int purgeOnce(File f) {
        File marker = new File(f.getParentFile(), MARKER);
        if (!f.isFile()) return 0;
        if (marker.isFile()) {
            ObsSteps.done(f.getParentFile(), ObsSteps.REGIONS_PURGE, ObsSteps.REGIONS_PURGE_N);
            return 0;
        }
        int n = purge(f);
        AtomicFiles.tryWrite(
                marker, n + " stale rows removed\n"); // a failed write: it runs again next session, and finds nothing
        ObsSteps.done(f.getParentFile(), ObsSteps.REGIONS_PURGE, ObsSteps.REGIONS_PURGE_N);
        return n;
    }

    private RegionRows() {}
}
