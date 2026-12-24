package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** The edit both run histories (augments and orbing) apply to their JSONL lines: delete or rename one run. */
public final class RunLogEdits {

    /**
     * The log's lines with the run logged at time {@code t} deleted ({@code rename == false}) or its custom name set
     * ({@code name} blank = back to the default). Rolls and other runs are kept as they are; a run is identified by its
     * timestamp (millisecond), so the first run with that time is changed.
     */
    public static List<String> editRun(List<String> lines, long t, boolean rename, String name) {
        List<String> out = new ArrayList<>(lines.size());
        boolean done = false;
        for (String line : lines) {
            if (done) {
                out.add(line);
                continue;
            }
            JsonObject o = Jsonl.object(line);
            if (o == null) {
                out.add(line);
                continue;
            }
            boolean hit = o.has("event")
                    && o.get("event").getAsString().equals("run")
                    && o.has("t")
                    && o.get("t").getAsLong() == t;
            if (!hit) {
                out.add(line);
                continue;
            }
            done = true;
            if (!rename) continue;
            if (name == null || name.isBlank()) o.remove("name");
            else o.addProperty("name", name.trim());
            out.add(o.toString());
        }
        return out;
    }

    private RunLogEdits() {}
}
