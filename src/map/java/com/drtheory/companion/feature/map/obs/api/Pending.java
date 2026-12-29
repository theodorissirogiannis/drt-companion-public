package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;

/**
 * What the map has seen but not yet pinned down: only chests. A chest whose block is known but no particle has typed it is drawn
 * as "pending" (faded, with a "?") until the data arrives; it becomes concrete by itself because the rule just reads the current
 * data. A plain trial spawner ({@link Chest#plain}) is no chest and never pending. The owner walks up to them (about
 * {@value #RANGE_HINT} blocks) during a capture. Pure (no Minecraft types).
 */
public final class Pending {

    /** How close you have to be for the missing data to arrive (chest particles, fish in view). */
    public static final int RANGE_HINT = 16;

    /** Why the chest is pending, or null when its type is known. */
    public static String chest(Chest c) {
        return ChestLayer.UNKNOWN.equals(c.type) && !c.plain
                ? "type not seen yet – go within ~" + RANGE_HINT + " blocks"
                : null;
    }

    /** "pending: 3 chests" ("1 chest" is singular), "" when there is nothing pending. */
    public static String status(int chests) {
        return chests > 0 ? "pending: " + chests + (chests == 1 ? " chest" : " chests") : "";
    }

    private Pending() {}
}
