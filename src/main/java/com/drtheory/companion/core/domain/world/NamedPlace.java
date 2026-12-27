package com.drtheory.companion.core.domain.world;

import org.jspecify.annotations.Nullable;

/**
 * What the map calls a spot: its region, the named place that holds it (or the nearest one) and whether that place is an
 * outpost. Either name may be null, never both.
 */
public record NamedPlace(@Nullable String region, @Nullable String place, boolean outpost) {

    /** A place that is no outpost. */
    public NamedPlace(@Nullable String region, @Nullable String place) {
        this(region, place, false);
    }
}
