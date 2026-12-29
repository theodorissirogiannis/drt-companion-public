package com.drtheory.companion.feature.map.obs.routes.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.routes.RouteStore;
import com.drtheory.companion.feature.map.obs.routes.RoutesLayer;

/** The entry point of the drawn routes (lines, panel and editor) for the map: its layer (see {@link MapLayer}). */
public final class RouteLayer {

    public static MapLayer layer() {
        return RoutesLayer.INSTANCE;
    }

    /** Writes the routes of every world that changed. */
    public static void saveAll() {
        RouteStore.saveAll();
    }

    private RouteLayer() {}
}
