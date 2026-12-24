package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code drt-companion/upgrade.json}: the steps applied so far (id to time), the backup the run made, and whether the
 * upgrade is {@code pending} or {@code done} (then {@code completed} is {@code "3.2.0"}). Written atomically.
 */
public final class UpgradeLog {

    public static final String FILE = "upgrade.json";
    public static final int SCHEMA = 1;
    public static final String COMPLETED = "3.2.0";
    public static final String PENDING = "pending";
    public static final String DONE = "done";

    private final Map<String, String> steps = new LinkedHashMap<>();
    private String backup = "";
    private String state = PENDING;

    public Map<String, String> steps() {
        return steps;
    }

    public String backup() {
        return backup;
    }

    public void setBackup(String backup) {
        this.backup = backup;
    }

    public boolean isDone() {
        return DONE.equals(state);
    }

    public void setDone(boolean done) {
        state = done ? DONE : PENDING;
    }

    /** A copy, for restoring after a failed run. */
    public UpgradeLog copy() {
        UpgradeLog c = new UpgradeLog();
        c.steps.putAll(steps);
        c.backup = backup;
        c.state = state;
        return c;
    }

    public static File file(File dataDir) {
        return new File(dataDir, FILE);
    }

    /** The log of {@code dataDir}, or null when there is none (or it cannot be read). */
    public static UpgradeLog read(File dataDir) {
        File f = file(dataDir);
        if (!f.isFile()) return null;
        try {
            JsonObject o = JsonParser.parseString(AtomicFiles.readText(f)).getAsJsonObject();
            UpgradeLog log = new UpgradeLog();
            if (o.has("steps"))
                o.getAsJsonObject("steps")
                        .entrySet()
                        .forEach(e -> log.steps.put(e.getKey(), e.getValue().getAsString()));
            if (o.has("backup")) log.backup = o.get("backup").getAsString();
            log.state =
                    o.has("completed") && COMPLETED.equals(o.get("completed").getAsString()) ? DONE : PENDING;
            return log;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Writes the log; false when the disk refused. */
    public boolean write(File dataDir) {
        JsonObject o = new JsonObject();
        o.addProperty("version", SCHEMA);
        JsonObject s = new JsonObject();
        steps.forEach(s::addProperty);
        o.add("steps", s);
        o.addProperty("backup", backup);
        o.addProperty("state", state);
        if (isDone()) o.addProperty("completed", COMPLETED);
        return AtomicFiles.tryWrite(file(dataDir), Gsons.PRETTY.toJson(o));
    }
}
