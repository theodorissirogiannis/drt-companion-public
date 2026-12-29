package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import java.io.IOException;
import java.util.List;

/**
 * Where a {@link PackStore} reads its files from: the entry names it holds ({@code <world>/<layer>/r.<rx>.<rz>.png},
 * {@code <world>/observations/<file>}, {@code pack.json}) and the bytes of one entry. Two kinds exist: the zip in the config folder
 * ({@link ZipPackSource}) and the resources of the game ({@link ResourcePackSource}: a resource pack or a mod jar); a source another module contributes is wrapped
 * ({@link #adapt}).
 */
interface PackSource extends MapPackSource.Opened {

    /** {@code opened} as a {@link PackSource}. */
    static PackSource adapt(MapPackSource.Opened opened) {
        if (opened instanceof PackSource p) return p;
        return new PackSource() {
            @Override
            public List<String> names() {
                return opened.names();
            }

            @Override
            public byte[] read(String name) throws IOException {
                return opened.read(name);
            }

            @Override
            public void close() {
                opened.close();
            }
        };
    }
}
