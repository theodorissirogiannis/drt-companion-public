package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.platform.map.MapPlaces;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The glue between the map's extra places ({@code Waypoints.extra}) and the {@link MapPlaces} service a module provides
 * (the marked shops): the map asks, the module answers while it is active.
 */
public final class ExtraPlaces {

    private static @Nullable ServiceRef<MapPlaces> source;

    private ExtraPlaces() {}

    /** The map module, at registration: where the provider is found. */
    public static synchronized void bind(ServiceRef<MapPlaces> ref) {
        source = ref;
    }

    private static @Nullable MapPlaces provider() {
        ServiceRef<MapPlaces> r = source;
        return r == null ? null : r.find();
    }

    static List<WorldCatalog.Place> places() {
        MapPlaces p = provider();
        return p == null ? List.of() : p.places(MapModule.drawWorld());
    }

    static void remove(WorldCatalog.Place place) {
        MapPlaces p = provider();
        if (p != null) p.remove(place);
    }

    static String removeLabel(WorldCatalog.Place place) {
        MapPlaces p = provider();
        return p == null ? "Remove" : p.removeLabel(place);
    }
}
