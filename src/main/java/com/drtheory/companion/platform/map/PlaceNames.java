package com.drtheory.companion.platform.map;

import com.drtheory.companion.core.domain.world.NamedPlace;
import org.jspecify.annotations.Nullable;

/**
 * Names a spot of the world the player is in, as a service the map module provides (its regions and sub-regions): the HUD's party
 * frame asks for the place line under a member and the death messages for where a character died: one rule for both. The HUD module reads it by reference, so it holds no class of the map. With the map
 * off or its pack missing nothing provides it and no line is drawn.
 */
public interface PlaceNames {

    /** The names of the spot (x, z in block coordinates of the current world), or null when the map knows nothing there. */
    @Nullable
    NamedPlace at(double x, double z);
}
