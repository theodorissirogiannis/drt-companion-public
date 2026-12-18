package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a folder records about its files that the files cannot carry themselves, in its {@code migrations.json}:
 * {@code {"version":2,"files":{"waypoints.json":1,...},"steps":{"regions-purge":2,...}}}.
 *
 * <p>{@code files}: a top-level array ({@code waypoints.json}) or a map keyed by entries ({@code deleted_runs.json}, {@code run_names.json},
 * {@code shops_seen.json}, {@code wiki-elites.json}) is never wrapped in an object, so the record says which version of each was written;
 * a file it does not list is version 0.
 *
 * <p>{@code steps}: the one-off fixes of the data in this folder that have run, each as its name and the number of the step (the
 * generation of the rule: {@code regions-purge} 2 is the second purge rule). A step is in the record when it ran here or when its
 * legacy {@code .done} marker is next to the data; the markers are kept and still written, because an older jar reads only them. A step the
 * record does not list has not run.
 *
 * <p>{@link #stamp} and {@link #stampSteps} only add or raise entries (an older jar's record is never lowered, and what one section
 * does not know is kept) and write the file when something changed.
 */
public final class FolderVersions {

    /** The record's file name. */
    public static final String FILE = "migrations.json";

    /** The record's own version: 2 added {@code steps} (a record of version 1 has none). */
    public static final int VERSION = 2;

    private static final Schema SCHEMA = Schema.of(VERSION);

    /** The recorded versions of the folder's files (empty when there is no record or it cannot be read; it is then kept as {@code .bad-<epoch>}). */
    public static Map<String, Integer> read(File folder) {
        return section(folder, "files");
    }

    /** The recorded steps of the folder: name to step number. */
    public static Map<String, Integer> steps(File folder) {
        return section(folder, "steps");
    }

    private static Map<String, Integer> section(File folder, String name) {
        File record = new File(folder, FILE);
        return AtomicFiles.load(
                record,
                text -> {
                    Map<String, Integer> out = new TreeMap<>();
                    Schema.Upgraded up = SCHEMA.upgrade(text);
                    if (up.newer())
                        AtomicFiles.freeze(record, up.from()); // a newer jar's record is read, never rewritten
                    JsonObject files =
                            JsonParser.parseString(up.text()).getAsJsonObject().getAsJsonObject(name);
                    if (files != null)
                        files.entrySet()
                                .forEach(e -> out.put(e.getKey(), e.getValue().getAsInt()));
                    return out;
                },
                TreeMap::new);
    }

    /** The recorded version of one file; 0 when the record does not list it. */
    public static int of(File folder, String name) {
        return read(folder).getOrDefault(name, 0);
    }

    /** The recorded number of one step; 0 when it has not run here. */
    public static int step(File folder, String name) {
        return steps(folder).getOrDefault(name, 0);
    }

    /** Records that these files are at least at these versions; writes {@code migrations.json} only when that changes it. */
    public static void stamp(File folder, Map<String, Integer> versions) {
        raise(folder, "files", versions);
    }

    /** Records that these steps have run here, at least at these numbers; writes {@code migrations.json} only when that changes it. */
    public static void stampSteps(File folder, Map<String, Integer> steps) {
        raise(folder, "steps", steps);
    }

    /**
     * Freezes (read-only for the session, a copy kept as {@code <name>.v<N>.bak}) each existing file of {@code known} that the record lists
     * at a version above the one this jar writes: a newer jar wrote it in a shape this one would lose keys of. Run before {@link #stamp}.
     */
    public static void freezeNewer(File folder, Map<String, Integer> known) {
        Map<String, Integer> recorded = read(folder);
        known.forEach((name, version) -> {
            File f = new File(folder, name);
            int at = recorded.getOrDefault(name, 0);
            if (at > version && f.isFile()) AtomicFiles.freeze(f, at);
        });
    }

    private static synchronized void raise(File folder, String section, Map<String, Integer> values) {
        if (AtomicFiles.isFrozen(new File(folder, FILE))) return; // written by a newer jar: kept as it is
        Map<String, Integer> files = read(folder);
        Map<String, Integer> steps = steps(folder);
        Map<String, Integer> now = section.equals("files") ? files : steps;
        boolean changed = !new File(folder, FILE).isFile();
        for (Map.Entry<String, Integer> e : values.entrySet())
            if (now.getOrDefault(e.getKey(), -1) < e.getValue()) {
                now.put(e.getKey(), e.getValue());
                changed = true;
            }
        if (!changed) return;
        JsonObject o = SCHEMA.header();
        o.add("files", object(files));
        if (!steps.isEmpty()) o.add("steps", object(steps));
        AtomicFiles.tryWrite(new File(folder, FILE), Gsons.PRETTY.toJson(o) + "\n");
    }

    private static JsonObject object(Map<String, Integer> m) {
        JsonObject o = new JsonObject();
        m.forEach(o::addProperty);
        return o;
    }

    private FolderVersions() {}
}
