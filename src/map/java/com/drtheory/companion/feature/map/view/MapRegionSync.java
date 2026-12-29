package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.RegionMode;
import com.drtheory.companion.feature.map.region.api.RegionLayer;

/** Tells the region overlay what the map screen wants it to show this frame (paint mode, development view, check). */
final class MapRegionSync {

    private MapRegionSync() {}

    static void apply(MapScreenTools paint, String world) {
        boolean devView = !paint.on() && WorldOptions.regionsButton(world) && MapAtlasState.mode() == RegionMode.DEV;
        RegionLayer.setView(
                paint.on() || devView,
                MapToolsHook.showObserved(),
                paint.on() && (MapToolsHook.selectedOnly() || MapToolsHook.reviewOn())
                        ? MapToolsHook.selectedArea()
                        : null,
                MapToolsHook.selectedSub(),
                paint.on() ? MapToolsHook.devTarget() : devView,
                paint.on() && MapToolsHook.checkOn());
    }
}
