package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.feature.shopping.markers.ShopWaypoints;
import com.drtheory.companion.platform.map.MapPlaces;

/** The map places of the marked shops, for the module to provide as the {@link MapPlaces} service. */
public final class ShopMarkerPlaces {

    private ShopMarkerPlaces() {}

    /** The service the map reads: one waypoint per marked shop in the player's dimension. */
    public static MapPlaces create() {
        return new ShopWaypoints();
    }
}
