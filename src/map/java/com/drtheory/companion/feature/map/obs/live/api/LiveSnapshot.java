package com.drtheory.companion.feature.map.obs.live.api;

import java.util.List;

/** One scan of the entities the client tracks: {@code level} is the client level it belongs to (identity), {@code at} the time of the scan in ms. */
public record LiveSnapshot(
        Object level, long at, List<LiveMob> mobs, List<LivePlayer> players, List<LivePlayer> npcs) {}
