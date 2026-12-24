package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.RegionMode;

/** Tells the region overlay what the map screen wants it to show this frame (paint mode, development view, check). */
final class MapRegionSync {

    private MapRegionSync() {}

    static void apply(MapScreenTools paint, String world) {
        boolean devView = !paint.on() && WorldOptions.regionsButton(world) && MapAtlasState.mode() == RegionMode.DEV;
        MapRegionOverlay.setForced(paint.on() || devView);
        MapRegionOverlay.setView(
                MapToolsHook.showObserved(),
                paint.on() && (MapToolsHook.selectedOnly() || MapToolsHook.reviewOn())
                        ? MapToolsHook.selectedArea()
                        : null,
                MapToolsHook.selectedSub());
        MapRegionOverlay.setDev(paint.on() ? MapToolsHook.devTarget() : devView);
        MapRegionOverlay.setCheck(paint.on() && MapToolsHook.checkOn());
    }
}
