package com.drtheory.companion.api.v0;

import com.drtheory.companion.core.id.Id;
import java.io.IOException;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A place a map pack can be read from: the contribution {@code drtcompanion:map/pack_source}. The map walks the
 * active sources in order and loads the first one that holds a pack; a source that fails to open is reported once
 * through the diagnostics and the pack that is loaded stays. Built in: the zip {@code config/drt-map-pack.zip}, then
 * the game's resources (a resource pack or a mod jar). Experimental (API v0).
 */
public interface MapPackSource {

    /** The source's id, in the diagnostics. */
    Id id();

    /**
     * Opens the source: null when it holds no pack (absent file, no tiles), so the next source is tried.
     *
     * @throws IOException when it exists but cannot be read
     */
    @Nullable
    Opened open() throws IOException;

    /** An open source: the files of one pack, by path relative to the pack root. */
    interface Opened extends AutoCloseable {

        /** Every file name the pack holds, e.g. {@code pack.json}, {@code <world>/<layer>/r.<rx>.<rz>.png}. */
        List<String> names();

        /** The bytes of one entry, or null when there is none. May be called off the main thread. */
        byte @Nullable [] read(String name) throws IOException;

        @Override
        void close();
    }
}
