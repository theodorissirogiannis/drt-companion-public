package com.drtheory.companion.platform.map;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.List;

/**
 * Places a module has the map draw like its own, as a service the module provides (the shopping module's marked shops):
 * asked every frame, drawn but never saved or listed. The map's own side (the host's {@code ExtraPlaces}) finds it while
 * the providing module is active, so with the module off or absent there are none.
 */
public interface MapPlaces {

    /** The places in the dimension the player is in, each filed under {@code mapWorld} (the map world on show). */
    List<WorldCatalog.Place> places(String mapWorld);

    /** Takes the place {@code p} stands for off (the place goes with it); nothing for any other place. */
    void remove(WorldCatalog.Place p);

    /** The map menu's row that removes {@code p}. */
    String removeLabel(WorldCatalog.Place p);
}
