package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.chests.api.ChestLayer;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import com.drtheory.companion.feature.map.obs.places.api.PlaceLayers;
import com.drtheory.companion.feature.map.obs.ponds.api.PondLayer;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import com.drtheory.companion.feature.map.vaultkeys.api.VaultKeyCategory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The map's observation categories (the {@link ObsCategory} contract), each added through its feature's {@code api}
 * entry point. {@link #all()} is the order of the ticks, flushes, disconnect saves, chat lines and kills; {@link #saving()}
 * is the order the files are made current before an export (the spawn areas first).
 */
public final class ObsCategoryList {

    private static final ObsCategory REGIONS = RegionLayer.category(),
            ORES = OreLayer.category(),
            PONDS = PondLayer.category(),
            SPAWNS = SpawnLayer.category(),
            CHESTS = ChestLayer.category(),
            BUILDINGS = PlaceLayers.categories().get(0),
            MARKS = PlaceLayers.categories().get(1),
            VAULT_KEYS = VaultKeyCategory.INSTANCE;

    private static final List<ObsCategory> ALL =
            List.of(REGIONS, ORES, PONDS, SPAWNS, CHESTS, BUILDINGS, VAULT_KEYS, MARKS);

    private static final List<ObsCategory> SAVING =
            List.of(REGIONS, ORES, SPAWNS, PONDS, CHESTS, BUILDINGS, VAULT_KEYS, MARKS);

    private static final Map<String, Schema> PACK_FILES = build();

    private static Map<String, Schema> build() {
        Map<String, Schema> m = new HashMap<>();
        for (ObsCategory c : ALL) m.putAll(c.packFiles());
        return Map.copyOf(m);
    }

    /** Every category: ticks, flushes, disconnects, chat and kills run in this order. */
    public static List<ObsCategory> all() {
        return ALL;
    }

    /** Every category in the order {@link ObsCategory#saveNow} runs before an export. */
    public static List<ObsCategory> saving() {
        return SAVING;
    }

    /** The version history of each observation file kind a pack carries, by file name. */
    public static Map<String, Schema> packFiles() {
        return PACK_FILES;
    }

    private ObsCategoryList() {}
}
