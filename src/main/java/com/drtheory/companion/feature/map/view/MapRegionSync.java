package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.RegionMode;

/** Tells the region overlay what the map screen wants it to show this frame (paint mode, development view, check). */
final class MapRegionSync {

    private MapRegionSync() {}

    static void apply(MapRegionPaint paint, String world) {
        boolean devView = !paint.on() && WorldOptions.regionsButton(world) && MapAtlasState.mode() == RegionMode.DEV;
        MapRegionOverlay.setForced(paint.on() || devView);
        MapRegionOverlay.setView(
                MapRegionPaint.showObserved(),
                paint.on() && (MapRegionPaint.selectedOnly() || MapRegionPaint.reviewOn())
                        ? MapRegionPaint.selectedArea()
                        : null,
                MapRegionPaint.selectedSub());
        MapRegionOverlay.setDev(paint.on() ? MapRegionPaint.devTarget() : devView);
        MapRegionOverlay.setCheck(paint.on() && MapRegionPaint.checkOn());
    }
}
