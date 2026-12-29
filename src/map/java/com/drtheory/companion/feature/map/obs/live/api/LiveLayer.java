package com.drtheory.companion.feature.map.obs.live.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.live.LiveEntities;
import com.drtheory.companion.feature.map.obs.live.MapLiveOverlay;
import net.minecraft.client.Minecraft;

/** The entry point of the live players and mobs for the map: its layer (see {@link MapLayer}). */
public final class LiveLayer {

    public static MapLayer layer() {
        return MapLiveOverlay.INSTANCE;
    }

    /** The latest scan of what the client tracks, rescanned first when it is stale; empty without a level. Call from the client thread. */
    public static LiveSnapshot snapshot(Minecraft mc) {
        return LiveEntities.snapshot(mc);
    }

    /** Whether a hot zone runs in the region the player is in. */
    public static boolean hotHere(Minecraft mc, long now) {
        return LiveEntities.hotHere(mc, now);
    }

    private LiveLayer() {}
}
