package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.map.obs.HotZoneElites;
import com.drtheory.companion.feature.map.obs.live.api.LiveLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.HotPromotions;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.platform.session.HotZoneQuery;
import net.minecraft.client.Minecraft;

/** The map's answer to {@link HotZoneQuery}: promoted entities, the hot region and the fixed spawn areas. */
public final class MapHotZoneQuery implements HotZoneQuery {

    @Override
    public String eliteReason(String uuid, String baseName, double x, double y, double z, long now) {
        boolean promoted = HotPromotions.SHARED.isPromoted(uuid);
        boolean region = !promoted && LiveLayer.hotHere(Minecraft.getInstance(), now);
        boolean fixed =
                region && HotZoneElites.atFixedArea(SpawnLayer.areas(MapModule.spawnWorld()), baseName, x, y, z);
        return HotZoneElites.reason(true, promoted, region, fixed);
    }
}
