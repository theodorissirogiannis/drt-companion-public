package com.drtheory.companion.feature.map.atlas;

/** Holds the bundled region data for the session: parsed once on first use (a few ms), then read-only. {@link #data} never throws. */
public final class AtlasStore {

    private static AtlasData data;
    private static boolean loaded;

    /** The bundled region data, or null when the jar lacks it. */
    public static synchronized AtlasData data() {
        if (!loaded) {
            data = AtlasLoader.load();
            loaded = true;
        }
        return data;
    }

    /** Forgets everything (tests). */
    static synchronized void reset() {
        data = null;
        loaded = false;
    }

    private AtlasStore() {}
}
