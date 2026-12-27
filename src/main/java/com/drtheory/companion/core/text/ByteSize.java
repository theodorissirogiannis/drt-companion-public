package com.drtheory.companion.core.text;

import java.util.Locale;

/** A size in bytes as text. */
public final class ByteSize {

    /** "3.4 MB", "820 KB", "12 B". */
    public static String human(long bytes) {
        if (bytes >= 1024L * 1024L) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        if (bytes >= 1024L) return (bytes / 1024L) + " KB";
        return bytes + " B";
    }

    private ByteSize() {}
}
