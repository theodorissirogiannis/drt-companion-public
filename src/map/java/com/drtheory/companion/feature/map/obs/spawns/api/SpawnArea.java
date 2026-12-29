package com.drtheory.companion.feature.map.obs.spawns.api;

import com.drtheory.companion.core.domain.world.MapLayers;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The read-only view of one observed mob spawn area: where mobs of one base name and tier were first seen (a box that
 * only grows by first sightings) and what is known of the pack. The collections are unmodifiable views; the observers
 * of the spawns feature own and change the data.
 */
public interface SpawnArea {

    int id();

    /** The base name of the mob. */
    String base();

    int tier();

    /** Bold name: an elite. */
    boolean elite();

    double minX();

    double maxX();

    double minY();

    double maxY();

    double minZ();

    double maxZ();

    double centerX();

    double centerY();

    double centerZ();

    /** The most distinct live UUIDs of the area in one sample (the size of the pack). */
    int peakAlive();

    /** Mobs of the area that died or vanished shortly after you hit them. */
    int kills();

    /** Every UUID ever seen in the area. */
    Set<String> uuids();

    /** Mobs seen by level, ascending. */
    Map<Integer, Integer> levels();

    /** Mobs seen by full name, the evidence for the base-name rule. */
    Map<String, Integer> names();

    /** Mobs seen by entity type id; empty for areas saved before this was kept. */
    Map<String, Integer> types();

    /** The entity type seen most in this area (ties: first seen), or null when none was recorded. */
    String mainType();

    /** The respawn samples in ms, the newest last. */
    List<Long> respawnMs();

    /** Median respawn time in ms, or -1 without samples. */
    long respawnEstimate();

    /** Vertical gap between the area's heights and a height (0 inside). */
    double vGap(double y);

    /** Whether the area is drawn on that layer: always on the surface, on a band when it overlaps the area's heights, never on caves. */
    boolean visibleOn(String layer);

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} does. */
    default boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }
}
