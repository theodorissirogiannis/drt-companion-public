package com.drtheory.companion.feature.map.region.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.region.MapRegionOverlay;
import com.drtheory.companion.feature.map.region.RegionColors;
import com.drtheory.companion.feature.map.region.RegionDevStore;
import com.drtheory.companion.feature.map.region.RegionLog;
import com.drtheory.companion.feature.map.region.RegionObs;
import com.drtheory.companion.feature.map.region.RegionPaintStore;
import net.minecraft.client.Minecraft;

/**
 * The entry point of the region outlines for the map: its layer (see {@link MapLayer}), the view state the map screen
 * and the paint tool push into it, and the counts the paint panel shows.
 */
public final class RegionLayer {

    /** The grey of a region's generic part. */
    public static final int GENERAL_RGB = RegionColors.GENERAL_RGB;

    public static MapLayer layer() {
        return MapRegionOverlay.INSTANCE;
    }

    /** The regions' part of the observation lifecycle (see {@link ObsCategory}). */
    public static ObsCategory category() {
        return RegionObs.INSTANCE;
    }

    /** The paint tool shows the layer whatever the Layers switch says (and on the caves layer). */
    public static void setForced(boolean forced) {
        MapRegionOverlay.setForced(forced);
    }

    /** The paint panel's switches, the dev view and the "Show missing" check, as the map screen wants them this frame. */
    public static void setView(
            boolean forced, boolean observed, String onlyArea, String onlySub, boolean dev, boolean check) {
        MapRegionOverlay.setForced(forced);
        MapRegionOverlay.setView(observed, onlyArea, onlySub);
        MapRegionOverlay.setDev(dev);
        MapRegionOverlay.setCheck(check);
    }

    /** Painted chunks (of the last drawn world and layer) that disagree with the samples. */
    public static int conflictCount() {
        return MapRegionOverlay.conflictCount();
    }

    /** Number of painted chunks that apply on the last drawn layer. */
    public static int paintedCount() {
        return MapRegionOverlay.paintedCount();
    }

    /** Writes the painted and the development chunks of every world that changed. */
    public static void saveAll() {
        RegionPaintStore.saveAll();
        RegionDevStore.saveAll();
    }

    /** Writes the region samples waiting in memory. */
    public static void flushLog() {
        RegionLog.flush();
    }

    /** One tick of the region sampling. */
    public static void tickLog(Minecraft mc) {
        RegionLog.tick(mc);
    }

    private RegionLayer() {}
}
