package com.drtheory.companion.feature.map.obs.chests.api;

import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.chests.ChestObs;
import com.drtheory.companion.feature.map.obs.chests.ChestObserver;
import com.drtheory.companion.feature.map.obs.chests.ChestSet;
import com.drtheory.companion.feature.map.obs.chests.MapChestOverlay;
import java.util.List;

/** The entry point of the loot chests for the map: its layer (see {@link MapLayer}) and the left click on a chest. */
public final class ChestLayer {

    /** The type of a chest that is not typed yet. */
    public static final String UNKNOWN = ChestSet.UNKNOWN;

    /** The type of a chest the type rules leave in the miscellaneous group. */
    public static final String MISC = ChestSet.MISC;

    public static MapLayer layer() {
        return MapChestOverlay.INSTANCE;
    }

    /** A left click on the chest under the pointer (a pending chest toggles its waypoint); whether the click was used. */
    public static boolean click(double mx, double my) {
        return MapChestOverlay.click(mx, my);
    }

    /** The chests' part of the observation lifecycle (see {@link ObsCategory}). */
    public static ObsCategory category() {
        return ChestObs.INSTANCE;
    }

    /** The recorded type of the chest at a block of the world being played ("unknown" when none or not recording). */
    public static String typeAt(int x, int y, int z) {
        return ChestObserver.typeAt(x, y, z);
    }

    /** The chests known in a world (a snapshot). */
    public static List<Chest> chests(String world) {
        return ChestObserver.chests(world);
    }

    /** Changes whenever the chests of a world do. */
    public static long version(String world) {
        return ChestObserver.version(world);
    }

    private ChestLayer() {}
}
