package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.DungeonInfo;
import com.drtheory.companion.platform.hudtext.RunHud;
import org.jspecify.annotations.Nullable;

/**
 * The {@link RunHud} service over the run state: the dungeon notes and the gateway timer. The HUD module
 * reads it while this module is active; with the run module off or absent it finds none and draws none of them.
 */
final class RunHudView implements RunHud {

    @Override
    public @Nullable DungeonInfo dungeon() {
        return DungeonTracker.info();
    }

    @Override
    public long @Nullable [] gatewayEnd() {
        return WorldEvents.expiry("Infernal Gateway");
    }
}
