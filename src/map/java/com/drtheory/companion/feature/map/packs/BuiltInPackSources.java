package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.packs.api.MapPacks;
import java.util.function.Supplier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * The pack source the player jar ships: the game's resources, read from the DRT Companion Map jar only
 * ({@link ResourcePackSource}). The zip in the config folder is a maptools source, contributed through
 * {@link MapPackSource} at {@link #ZIP_ORDER}.
 */
final class BuiltInPackSources {

    /** The zip's position (maptools): an explicit file wins over the resources. */
    static final int ZIP_ORDER = MapPacks.ZIP_ORDER;

    /** The resources' position. */
    static final int RESOURCES_ORDER = 200;

    /** The id maptools gives its zip source (the map checks it to know whether the zip is read). */
    static final Id ZIP_ID = MapPacks.ZIP_ID;

    static final Id RESOURCES_ID = Id.of("map", "pack_source", "resources");

    private BuiltInPackSources() {}

    /** {@code assets/drtcompanion/mappack/} of the Map jar: absent or without a tile is "no pack". */
    static MapPackSource resources(Supplier<@Nullable ResourceManager> manager) {
        return new MapPackSource() {
            @Override
            public Id id() {
                return RESOURCES_ID;
            }

            @Override
            public @Nullable Opened open() {
                ResourceManager rm = manager.get();
                if (rm == null) return null;
                PackSource s = new ResourcePackSource(rm);
                if (PackStore.holdsTiles(s)) return s;
                s.close();
                return null;
            }
        };
    }
}
