package com.drtheory.companion.feature.map.obs.ponds.api;

import com.drtheory.companion.core.domain.world.MapLayers;
import java.util.Map;

/**
 * The read-only view of one observed fish pond: how many fish it holds at most at once, what was caught there and
 * where its marker sits. The observers of the ponds feature own and change the data.
 */
public interface Pond {

    int id();

    /** The most distinct live fish seen inside the pond's area in one sample. */
    int peakFish();

    /** Catch messages credited to this pond. */
    int catches();

    /** Catch messages with no removed fish, credited to the nearest pond. */
    int unmatched();

    /** The fish variant of this pond, null when no fish of it was read yet. */
    String variant();

    /** Catches by species: the sum of the counts in the messages. */
    Map<String, Integer> catchesBySpecies();

    /** The DR fish species of the pond (the most caught one of the five, else the variant's), or null. */
    String species();

    /** The tier of the pond's species, 0 when unknown. */
    int tier();

    /** "Sardine ×14, Sardine of Luck ×4" (most caught first), or "" without catches. */
    String catchSummary();

    /** The x of the pond's marker: the mean of where fish were seen, else where one was last seen, else the middle of the area. */
    double markerX();

    double markerZ();

    /** The box {@code {minX, minZ, maxX, maxZ}} the fish were seen in (what a hovered pond outlines), blocks, the max edge exclusive. */
    double[] seenBox();

    /** Whether the pond is drawn on that map layer: always on the surface, on a band only when it overlaps the pond's heights, never on caves. */
    boolean visibleOn(String layer);

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} does. */
    default boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }
}
