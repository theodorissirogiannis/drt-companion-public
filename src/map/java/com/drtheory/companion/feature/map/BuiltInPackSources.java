package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.MapPackSource;
import com.drtheory.companion.core.id.Id;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/** The two pack sources the map ships, in this order of precedence: the zip in the config folder, the game's resources. */
final class BuiltInPackSources {

    /** The zip's position: an explicit file wins over the resources. */
    static final int ZIP_ORDER = 100;

    /** The resources' position. */
    static final int RESOURCES_ORDER = 200;

    static final Id ZIP_ID = Id.of("map", "pack_source", "zip");
    static final Id RESOURCES_ID = Id.of("map", "pack_source", "resources");

    private BuiltInPackSources() {}

    /** {@code <config dir>/drt-map-pack.zip}: absent is "no pack", a file that is not a readable zip throws. */
    static MapPackSource zip(Supplier<Path> file) {
        return new MapPackSource() {
            @Override
            public Id id() {
                return ZIP_ID;
            }

            @Override
            public @Nullable Opened open() throws IOException {
                Path f = file.get();
                if (f == null || !Files.isRegularFile(f)) return null;
                return new ZipPackSource(new ZipFile(f.toFile()));
            }
        };
    }

    /** {@code assets/drtcompanion/mappack/} of any resource pack or mod: absent or without a tile is "no pack". */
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
