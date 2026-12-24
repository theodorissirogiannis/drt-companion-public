package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.core.domain.world.MapLayers;
import java.util.List;
import java.util.Map;

/**
 * One point of interest on the map. {@code tier} 0 = untiered; {@code y} null = height unknown; {@code source} says
 * where it came from ("website", "wiki", "wiki sighting"); {@code extra} holds the group-specific tooltip lines
 * (size, sightings ...); a dungeon's bosses sit there under {@link #BOSSES} (names joined by a newline, they are not
 * markers of their own). Pure (no Minecraft types).
 */
public record Marker(
        MarkerGroup group,
        String name,
        int tier,
        int x,
        Integer y,
        int z,
        String region,
        String subRegion,
        String source,
        Map<String, String> extra) {

    /** The {@link #extra} key of a dungeon's boss names. */
    public static final String BOSSES = "bosses";

    /** The dungeon's boss names (empty for any other marker). */
    public List<String> bosses() {
        String b = extra == null ? null : extra.get(BOSSES);
        return b == null || b.isEmpty() ? List.of() : List.of(b.split("\n"));
    }

    /**
     * Whether the marker shows on that map layer: always on the surface; on a height band only when its height is
     * unknown or at / below the band's top (something at ground level is below a high band's ceiling and so is shown
     * there as in a look straight down); never on the caves layer.
     */
    public boolean visibleOn(String layer) {
        if (MapLayers.SURFACE.equals(layer)) return true;
        Integer b = MapLayers.bandNumber(layer);
        return b != null && (y == null || y <= MapLayers.bandMaxY(b));
    }

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} (Avalon City) does. */
    public boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }
}
