package com.drtheory.companion.feature.map;

import com.drtheory.companion.feature.map.obs.ChestObserver;
import com.drtheory.companion.platform.session.ChestIndex;

/** The map's answer to {@link ChestIndex}: the chest records of the world being played. */
public final class MapChestIndex implements ChestIndex {

    @Override
    public String typeAt(int x, int y, int z) {
        return ChestObserver.typeAt(x, y, z);
    }
}
