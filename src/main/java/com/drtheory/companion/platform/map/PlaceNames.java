package com.drtheory.companion.platform.map;

import org.jspecify.annotations.Nullable;

/**
 * Names a spot of the world the player is in, as a service the map module provides (its regions and sub-regions): the HUD's party
 * frame asks for the place line under a member. The HUD module reads it by reference, so it holds no class of the map. With the map
 * off or its pack missing nothing provides it and no line is drawn.
 */
public interface PlaceNames {

    /** What the map calls a spot: its region and the named place nearest to it. Either may be null, never both. */
    record Names(@Nullable String region, @Nullable String place) {}

    /** The names of the spot (x, z in block coordinates of the current world), or null when the map knows nothing there. */
    @Nullable
    Names at(double x, double z);
}
