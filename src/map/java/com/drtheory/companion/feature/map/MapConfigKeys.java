package com.drtheory.companion.feature.map;

import java.util.Set;

/**
 * Keys of the config's {@code map} section that p17a retired, so the load drops them: the old "Layers" switches (live mobs, NPCs,
 * elites, players, spawn areas, region overlays and the three atlas layers: mobs and NPCs follow the MARKERS menu now, the rest
 * are gone) and the minimap's flags that are no longer options (spawn areas, markers, region outlines, the pending-chest arrow, and
 * the older {@code regions} / {@code elites} names). A kept {@code markers.ov_mobs=false} would hide every live mob on both maps
 * with no switch left to turn it back on. Pure.
 */
public final class MapConfigKeys {

    private static final Set<String> RETIRED = Set.of(
            "markers.ov_mobs",
            "markers.ov_npcs",
            "markers.ov_elites",
            "markers.ov_players",
            "markers.ov_regions",
            "markers.ov_spawns",
            "markers.ov_atlas_major",
            "markers.ov_atlas_named",
            "markers.ov_atlas_territory",
            "markers.ov_atlas",
            "minimap.spawns",
            "minimap.markers",
            "minimap.atlas",
            "minimap.pending_arrow",
            "minimap.regions",
            "minimap.elites");

    public static boolean retired(String key) {
        return RETIRED.contains(key);
    }

    private MapConfigKeys() {}
}
