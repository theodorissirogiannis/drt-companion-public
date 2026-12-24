package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.BundledJson;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The map's markers, loaded lazily: markers.json from the jar once, the wiki-derived ones re-read every
 * {@value #REFRESH_MS} ms so a named elite seen in play shows up while the map is open. A missing markers.json
 * leaves the website groups empty.
 */
public final class MarkerStore {

    private static final long REFRESH_MS = 5000L;
    private static MarkerSet.Website website;
    private static MarkerSet set = MarkerSet.empty();
    private static long builtAt;

    public static synchronized MarkerSet get() {
        long now = System.currentTimeMillis();
        if (website == null) {
            website = BundledJson.read(
                    "/assets/drtcompanion/map/markers.json",
                    t -> MarkerSet.parseWebsite(new StringReader(t)),
                    new MarkerSet.Website(Map.of(), Set.of()));
            builtAt = 0;
        }
        if (now - builtAt > REFRESH_MS) {
            List<WorldCatalog.Region> regions = WorldCatalog.regions();
            set = MarkerSet.merge(
                    website.byWorld(),
                    WikiMarkers.withConquests(WikiMarkers.build(regions, WorldCatalog.elites())),
                    website.pending());
            builtAt = now;
        }
        return set;
    }

    private MarkerStore() {}
}
