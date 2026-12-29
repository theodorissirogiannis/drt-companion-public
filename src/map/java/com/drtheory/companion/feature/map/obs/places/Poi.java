package com.drtheory.companion.feature.map.obs.places;

import java.util.Locale;
import java.util.UUID;

/**
 * One hand-placed point of interest on a dungeon map: a stable id, a name, an optional note, a block position and the time it was made
 * (epoch ms). The id survives renames and moves, so a map pack's copy of the same point is recognised (and a deleted one stays deleted).
 * Pure.
 */
public record Poi(String id, String name, String note, int x, int y, int z, long created) {

    /** Longest note (the dialog's limit; a longer one in a file is cut). */
    public static final int MAX_NOTE = 256;

    public Poi {
        name = name == null || name.isBlank() ? "Point of interest" : name.trim();
        note = note == null ? "" : note.trim();
        if (note.length() > MAX_NOTE) note = note.substring(0, MAX_NOTE).trim();
        if (id == null || id.isBlank()) id = legacyId(name, x, y, z);
    }

    /** A new point: the id is the creation time and a random part. */
    public static Poi create(String name, String note, int x, int y, int z, long created) {
        return new Poi(created + "-" + UUID.randomUUID().toString().substring(0, 8), name, note, x, y, z, created);
    }

    /** A point of the old file format (no id): the same on every install, so a pack's copy of it matches the local one. */
    public static String legacyId(String name, int x, int y, int z) {
        return "legacy-"
                + Integer.toHexString((name.toLowerCase(Locale.ROOT) + "|" + x + "|" + y + "|" + z).hashCode());
    }

    /** The same point with other text (same id, spot and time). */
    public Poi withText(String newName, String newNote) {
        return new Poi(id, newName, newNote, x, y, z, created);
    }
}
