package com.drtheory.companion.feature.map.markers;

/**
 * The kinds of map marker and where each comes from (plan Q4). {@link #id} is the key in markers.json and the suffix of
 * the config switch {@code map.markers.<id>}. Website groups are generated into markers.json
 * (scripts/map/gen_markers.py); outposts and named elites come from the mod's own wiki data. Teleport books are gone
 * from the game and have no group: a "teleport_books" row in markers.json has no group ({@link #of} null) and is skipped.
 * Pure (no Minecraft types).
 */
public enum MarkerGroup {
    DUNGEONS("dungeons", "Dungeons", true),
    RIFTS("rifts", "Rifts", true),
    ALTARS("altars", "Altars", true),
    HEARTHSTONES("hearthstones", "Hearthstones", true),
    /** Not markers: the live NPCs the client tracks ({@code map.obs.live.api.LiveEntities}); one flat switch in the MARKERS menu. */
    NPCS("npcs", "NPCs", false),
    /** Not markers: the observed spawn areas of elites that are not named elites ({@code map.obs.SpawnArea}); tiers T1-T5 have their own switches ({@link MarkerFilter#kindTierOn}). */
    /** Not markers: the observed spawn areas of plain mobs and the live mobs ({@code map.obs.SpawnArea}, {@code LiveMob}); tiers T1-T5 have their own switches. */
    MOBS("mobs", "Mobs", false),
    ELITES("elites", "Elites", false),
    NAMED_ELITES("named_elites", "Named elites", false),
    OUTPOSTS("outposts", "Outposts", false),
    /** Not markers: the ore veins the map learned ({@code map.obs.ores.api.OreSet}); here so the one filter panel switches them. */
    ORES("ores", "Ores", false),
    /** Not markers: the loot chests the map learned ({@code map.obs.ChestSet}); here so the one filter panel switches them (and the tier chips apply). */
    CHESTS("chests", "Chests", false),
    /** Not markers: the fish ponds the map learned ({@code map.obs.ponds.api.PondSet}); the tier chips apply by the pond's fish tier. */
    PONDS("ponds", "Ponds", false),
    /** Not markers: the points of interest the player placed by hand on a dungeon map ({@code map.obs.places.api.Pois}); one flat switch in the MARKERS menu. */
    POIS("pois", "Points of interest", false),
    /** Not markers: the beacons of a conquest map ({@code map.obs.places.api.Beacons}); one flat switch in the MARKERS menu. */
    BEACONS("beacons", "Beacons", false),
    /** The conquest entrances on Andalucia ({@link WikiMarkers#CONQUESTS}), given by the owner; one flat switch in the MARKERS menu. */
    CONQUESTS("conquests", "Conquests", false);
    public final String id, label;
    /** Whether markers.json (the website) supplies this group, so it can be "pending" until the file has data. */
    public final boolean website;

    MarkerGroup(String id, String label, boolean website) {
        this.id = id;
        this.label = label;
        this.website = website;
    }

    /** The group with that id, or null. */
    public static MarkerGroup of(String id) {
        for (MarkerGroup g : values()) if (g.id.equals(id)) return g;
        return null;
    }
}
