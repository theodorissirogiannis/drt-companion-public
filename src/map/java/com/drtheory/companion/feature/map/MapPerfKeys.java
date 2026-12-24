package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.diag.Perf;

/** The map's perf keys (written as the bare name in the {@code perf} row) and counters. */
public final class MapPerfKeys {
    public static final Perf.Key SURFACE = Perf.key("map", "surface");
    public static final Perf.Key CAVE_BAND = Perf.key("map", "cave_band");
    public static final Perf.Key ORE = Perf.key("map", "ore");
    public static final Perf.Key CHESTS = Perf.key("map", "chests");
    public static final Perf.Key PONDS = Perf.key("map", "ponds");
    public static final Perf.Key WATER_FILL = Perf.key("map", "water_fill");
    public static final Perf.Key SPAWNS = Perf.key("map", "spawns");
    public static final Perf.Key LIVE_ENTITIES = Perf.key("map", "live_entities");
    public static final Perf.Key REGION_LOG = Perf.key("map", "region_log");
    public static final Perf.Key PNG_ENCODE = Perf.key("map", "png_encode");
    public static final Perf.Key TEXTURE_UPLOAD = Perf.key("map", "texture_upload");
    public static final Perf.Key OBS_SAVE = Perf.key("map", "obs_save");
    public static final Perf.Key MINIMAP = Perf.key("map", "minimap");
    public static final Perf.Key OVERLAYS = Perf.key("map", "overlays");
    public static final Perf.Key TILES_DRAW = Perf.key("map", "tiles_draw");
    public static final Perf.Key OV_CHESTS = Perf.key("map", "ov_chests");
    public static final Perf.Key OV_ORES = Perf.key("map", "ov_ores");
    public static final Perf.Key OV_SPAWNS = Perf.key("map", "ov_spawns");
    public static final Perf.Key OV_PONDS = Perf.key("map", "ov_ponds");
    public static final Perf.Key OV_MARKERS = Perf.key("map", "ov_markers");
    public static final Perf.Key OV_REGIONS = Perf.key("map", "ov_regions");
    public static final Perf.Key OV_ATLAS = Perf.key("map", "ov_atlas");
    public static final Perf.Key OV_LIVE = Perf.key("map", "ov_live");
    public static final Perf.Key PENDING = Perf.key("map", "pending");
    public static final Perf.Key TOOLTIP = Perf.key("map", "tooltip");
    public static final Perf.Key INDEX_BUILD = Perf.key("map", "index_build");
    public static final Perf.Key GROUP_BUILD = Perf.key("map", "group_build");
    public static final Perf.Key SPAWN_MERGE = Perf.key("map", "spawn_merge");
    public static final Perf.Key REGION_BUILD = Perf.key("map", "region_build");

    public static final Perf.Counter SCANNED = Perf.counter("scanned");
    public static final Perf.Counter SKIPPED_DONE = Perf.counter("skipped_done");
    public static final Perf.Counter CHEST_FOUND = Perf.counter("chest_found");
    public static final Perf.Counter CHEST_TYPED = Perf.counter("chest_typed");

    private MapPerfKeys() {}
}
