package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 3.2.4: Capture is a required module. Its old switch (its entry in the {@code modules} map) was the run
 * switch: a stored {@code false} becomes {@code capture.saveToDisk: false} (unless that key is already set), and the
 * module entry is dropped either way. Idempotent: the entry is gone after the first run.
 */
public final class CaptureRequiredStep implements MigrationStep {

    private static final String ENTRY = ModulesMapStep.RUN_ID;

    @Override
    public String id() {
        return "drtcompanion:core/capture-required";
    }

    @Override
    public String description() {
        return "the Capture module switch became the setting \"Save runs to disk\"";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File f = ctx.configFile();
        if (!f.isFile()) return;
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException unreadable) {
            return; // CompanionConfig quarantines a file it cannot read
        }
        if (!convert(root)) return;
        AtomicFiles.write(f, Gsons.PRETTY.toJson(root));
        ctx.log().info("capture-required: the Capture module entry became capture.saveToDisk");
    }

    /** Converts {@code root} in place; false when there was no module entry. */
    static boolean convert(JsonObject root) {
        JsonElement modules = root.get("modules");
        if (modules == null
                || !modules.isJsonObject()
                || !modules.getAsJsonObject().has(ENTRY)) return false;
        JsonElement entry = modules.getAsJsonObject().remove(ENTRY);
        if (isOff(entry)) {
            JsonElement cap = root.get("capture");
            if (cap == null) {
                cap = new JsonObject();
                root.add("capture", cap);
            }
            if (cap.isJsonObject() && !cap.getAsJsonObject().has("saveToDisk"))
                cap.getAsJsonObject().addProperty("saveToDisk", false);
        }
        return true;
    }

    private static boolean isOff(JsonElement entry) {
        JsonElement v = entry.isJsonObject() ? entry.getAsJsonObject().get("enabled") : entry;
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean() && !v.getAsBoolean();
    }
}
