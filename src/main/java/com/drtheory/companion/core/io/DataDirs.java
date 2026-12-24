package com.drtheory.companion.core.io;

import java.io.File;
import org.jspecify.annotations.Nullable;

/**
 * The data folder ({@code <.minecraft>/drt-companion/}) and each module's folder in it ({@code drt-companion/<module>/}).
 * The host sets the root once it knows it; every writer and reader asks for its own module's folder here and never builds
 * a path from the root itself. A folder is created by the first write into it. Where each file lives is {@link DataLayout}.
 */
public final class DataDirs {

    private static volatile @Nullable File root;

    private DataDirs() {}

    /** Sets the data folder; null before it is known (and in tests that start clean). */
    public static void setRoot(@Nullable File dataRoot) {
        root = dataRoot;
    }

    /** The data folder, or null before {@link #setRoot}. Only the host, the wipe and the migration code use this. */
    public static @Nullable File root() {
        return root;
    }

    /** The folder of {@code module} (the first segment of its id, e.g. {@code augment}), or null before the root is known. */
    public static @Nullable File of(String module) {
        File r = root;
        return r == null ? null : new File(r, module);
    }

    /** The folder of the core's own files ({@code core/}). */
    public static @Nullable File core() {
        return of(DataLayout.CORE);
    }
}
