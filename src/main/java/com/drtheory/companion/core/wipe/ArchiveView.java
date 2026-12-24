package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.DataLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** What the lists read: the archived wipes and the files in their folders. Nothing here writes. */
public final class ArchiveView {

    private ArchiveView() {}

    /** One archived wipe for a list: the wipe and how many rows of the list's file it holds. */
    public record Group(Wipe wipe, int count) {}

    /** {@code <module>/archive/<wipe>/<name>}, the module being the owner of {@code name}. */
    public static File file(File dir, String wipeId, String name) {
        return DataLayout.archived(dir, wipeId, name);
    }

    /** The archived wipes (newest first) with their row counts of {@code kind}; empty when the data folder is unknown. */
    public static List<Group> groups(File dir, Kind kind) {
        List<Group> out = new ArrayList<>();
        if (dir == null) return out;
        for (Wipe w : Wipes.archived(dir)) out.add(new Group(w, w.archived().count(kind.file())));
        return out;
    }

    /** Every archived wipe's rows read with {@code read} (the "All wipes" statistics), newest wipe first. */
    public static <T> List<T> all(File dir, Kind kind, Function<File, List<T>> read) {
        List<T> out = new ArrayList<>();
        for (Group g : groups(dir, kind))
            out.addAll(read.apply(file(dir, g.wipe().id(), kind.file())));
        return out;
    }
}
