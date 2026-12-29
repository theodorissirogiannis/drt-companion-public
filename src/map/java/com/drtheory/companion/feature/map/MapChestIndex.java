package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import com.drtheory.companion.platform.session.ChestIndex;

/** The map's answer to {@link ChestIndex}: the chest records of the world being played. */
public final class MapChestIndex implements ChestIndex {

    @Override
    public String typeAt(int x, int y, int z) {
        return ChestLayer.typeAt(x, y, z);
    }
}
