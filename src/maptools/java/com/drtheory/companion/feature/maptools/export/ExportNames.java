package com.drtheory.companion.feature.maptools.export;

import java.util.function.Predicate;

/** File names of exported packs, made unique with a {@code -2}, {@code -3} ... suffix. Pure. */
public final class ExportNames {

    /** {@code base}, or the first of {@code base-2}, {@code base-3} ... that {@code exists} does not know. */
    public static String unique(String base, Predicate<String> exists) {
        if (!exists.test(base)) return base;
        for (int n = 2; ; n++) if (!exists.test(base + "-" + n)) return base + "-" + n;
    }

    private ExportNames() {}
}
