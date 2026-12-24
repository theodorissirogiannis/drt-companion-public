package com.drtheory.companion.platform.hudtext;

import com.drtheory.companion.core.domain.DungeonInfo;
import org.jspecify.annotations.Nullable;

/**
 * What the HUD draws from the run side, as a service: the dungeon notes under the Dungeon bar and the
 * time left of an Infernal Gateway. The HUD module reads it by reference, so it holds no class of the run feature.
 */
public interface RunHud {

    /** What DR told on entering the current dungeon, or null. */
    @Nullable
    DungeonInfo dungeon();

    /** {end ms, 1 if exact} of the open Infernal Gateway, or null. */
    long @Nullable [] gatewayEnd();
}
