package com.drtheory.companion.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One-off (3.1.3): lays out the mod's own {@code .json} files that an older jar left on a single line the way their writers lay them out
 * now. It covers the {@code .json} files in the data folder and in {@code map/observations/<world>/}; {@code run_current.json} (a
 * crash-recovery file, kept compact on purpose), {@code .jsonl}, {@code .gz}, {@code archive/} and {@code map/atlas/} are not touched.
 * The content is unchanged. The step is recorded in the data folder's {@code migrations.json} ({@value #STEP}).
 */
public final class ReadableJson {

    /** The step in {@code migrations.json}. */
    public static final String STEP = "readable-json";

    private static final Logger LOG = LoggerFactory.getLogger("DRT Companion");

    /** The files laid out as one row per line: their writers use {@link Gsons#prettyRows}. */
    private static final java.util.Set<String> ROWS = java.util.Set.of("ores.json", "npcs.json");

    /** Runs once per data folder; returns how many files were rewritten. */
    public static int run(File dataDir) {
        File core = DataLayout.coreDir(dataDir);
        if (FolderVersions.step(core, STEP) >= 1) return 0;
        int n = 0;
        for (String owner : DataLayout.owners()) {
            n += layOut(DataLayout.dir(dataDir, owner));
            n += layOut(DataLayout.stateDir(dataDir, owner));
        }
        File[] worlds = new File(dataDir, "map/observations").listFiles(File::isDirectory);
        if (worlds != null) for (File w : worlds) n += layOut(w);
        FolderVersions.stampSteps(core, Map.of(STEP, 1));
        if (n > 0) LOG.info(LogTag.CORE + "{} data files are now laid out readable", n);
        return n;
    }

    private static int layOut(File folder) {
        File[] files = folder.listFiles(
                f -> f.isFile() && f.getName().endsWith(".json") && !f.getName().equals("run_current.json"));
        int n = 0;
        if (files != null) for (File f : files) if (layOutOne(f)) n++;
        return n;
    }

    private static boolean layOutOne(File f) {
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).strip();
            if (text.isEmpty() || text.indexOf('\n') >= 0 || AtomicFiles.isFrozen(f)) return false;
            JsonElement e = JsonParser.parseString(text);
            String out = ROWS.contains(f.getName()) && e.isJsonObject()
                    ? Gsons.prettyRows((JsonObject) e)
                    : Gsons.PRETTY.toJson(e);
            if (out.indexOf('\n') < 0) return false; // a value that is one line in any layout ({} or [])
            return AtomicFiles.tryWrite(f, out);
        } catch (IOException ex) {
            Failures.io(f.toPath(), ex);
            return false;
        } catch (RuntimeException ex) {
            Failures.skipped("ReadableJson " + f.getName(), ex); // not JSON: left as it is
            return false;
        }
    }

    private ReadableJson() {}
}
