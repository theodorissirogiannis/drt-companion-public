package com.drtheory.companion.feature.map.packs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The spelling of band folders inside a pack. In memory a band layer is always {@code band_+13} ({@link MapLayers#bandLayer}); a
 * pack that is read as game resources cannot hold {@code +} (not a valid resource path character), so packs store positive bands
 * as {@code band_13}. Negative bands ({@code band_-2}) are the same in both. {@link #canonical} wraps a source so that both
 * spellings read as the canonical one.
 */
public final class PackNames {

    private static final Pattern STORED = Pattern.compile("(?<=/)band_(\\d+)(?=/)");
    private static final Pattern CANONICAL = Pattern.compile("(?<=/)band_\\+(\\d+)(?=/)");

    private PackNames() {}

    /** {@code world/band_13/r.0.0.png} to {@code world/band_+13/r.0.0.png}; other names are unchanged. */
    static String fromStored(String name) {
        return STORED.matcher(name).replaceFirst("band_+$1");
    }

    /** {@code world/band_+13/r.0.0.png} to {@code world/band_13/r.0.0.png}; other names are unchanged. */
    public static String toStored(String name) {
        return CANONICAL.matcher(name).replaceFirst("band_$1");
    }

    /** A source whose names use the canonical band spelling and whose reads accept it (new spelling first, then the old). */
    static PackSource canonical(PackSource inner) {
        return new PackSource() {
            @Override
            public List<String> names() {
                List<String> out = new ArrayList<>();
                for (String n : inner.names()) out.add(fromStored(n));
                return out;
            }

            @Override
            public byte[] read(String name) throws IOException {
                String stored = toStored(name);
                byte[] b = inner.read(stored);
                return b != null || stored.equals(name) ? b : inner.read(name);
            }

            @Override
            public void close() {
                inner.close();
            }
        };
    }
}
