package com.drtheory.companion.feature.map;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Predicate;

/** Folder names of captures: {@code yyyy-MM-dd_HH-mm-ss}, made unique with a {@code -2}, {@code -3} ... suffix. Pure. */
public final class CaptureNames {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    public static String folderName(LocalDateTime time) {
        return FORMAT.format(time);
    }

    /** {@code base}, or the first of {@code base-2}, {@code base-3} ... that {@code exists} does not know. */
    public static String unique(String base, Predicate<String> exists) {
        if (!exists.test(base)) return base;
        for (int n = 2; ; n++) if (!exists.test(base + "-" + n)) return base + "-" + n;
    }

    private CaptureNames() {}
}
