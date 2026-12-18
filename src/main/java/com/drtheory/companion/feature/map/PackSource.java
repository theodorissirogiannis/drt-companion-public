package com.drtheory.companion.feature.map;

import java.io.IOException;
import java.util.List;

/**
 * Where a {@link PackStore} reads its files from: the entry names it holds ({@code <world>/<layer>/r.<rx>.<rz>.png},
 * {@code <world>/observations/<file>}, {@code pack.json}) and the bytes of one entry. Two kinds exist: the zip in the config folder
 * ({@link ZipPackSource}) and the resources of the game ({@link ResourcePackSource}: a resource pack or a mod jar).
 */
interface PackSource extends AutoCloseable {

    /** Every file name the source holds, relative to the pack root. */
    List<String> names();

    /** The bytes of an entry, or null when the source has no such entry. May be called off the main thread. */
    byte[] read(String name) throws IOException;

    @Override
    void close();
}
