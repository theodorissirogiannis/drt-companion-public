package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 3.2.0: the eight module booleans of {@code config/drtcompanion.json} ({@code modules.hud: true}) become one entry per
 * module id ({@code modules."drtcompanion:hud": {"enabled": true}}). A value that is not a boolean is dropped (the module
 * keeps its default). A file from 3.1.2 or older with {@code capture.debugLogging} on and no Debug entry starts with the
 * Debug module on. A file with {@code capture.captureOnStart} as a boolean and no Run entry gets the Run module
 * ({@code drtcompanion:capture}) switched as that setting was (Capture is the run switch now; the old key stays unread).
 * Every other key stays as it is.
 */
public final class ModulesMapStep implements MigrationStep {

    /** Old key to new module id, in the order the entries are written. */
    private static final Map<String, String> TABLE = new LinkedHashMap<>();

    static {
        TABLE.put("hud", "drtcompanion:hud");
        TABLE.put("chats", "drtcompanion:hud/chat_feed");
        TABLE.put("augment", "drtcompanion:augment");
        TABLE.put("orbing", "drtcompanion:orbing");
        TABLE.put("shopping", "drtcompanion:shopping");
        TABLE.put("protection", "drtcompanion:protection");
        TABLE.put("wiki", "drtcompanion:wiki");
        TABLE.put("debug", "drtcompanion:debug");
    }

    private static final String DEBUG_ID = "drtcompanion:debug";
    private static final String RUN_ID = "drtcompanion:capture";

    @Override
    public String id() {
        return "drtcompanion:core/modules-map";
    }

    @Override
    public String description() {
        return "module switches stored per module id";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File f = ctx.configFile();
        if (!f.isFile()) return;
        String text = Files.readString(f.toPath(), StandardCharsets.UTF_8);
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) return;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException unreadable) {
            return; // CompanionConfig quarantines a file it cannot read
        }
        if (!convert(root)) return;
        AtomicFiles.write(f, Gsons.PRETTY.toJson(root));
        ctx.log().info("modules-map: module switches converted");
    }

    /** Converts {@code root} in place; false when there was nothing to do. */
    static boolean convert(JsonObject root) {
        JsonObject old =
                root.has("modules") && root.get("modules").isJsonObject() ? root.getAsJsonObject("modules") : null;
        boolean hasOld = false;
        boolean hasNew = false;
        if (old != null) {
            for (String k : old.keySet()) {
                if (TABLE.containsKey(k)) hasOld = true;
                else if (k.startsWith("drtcompanion:")) hasNew = true;
            }
        }
        boolean debugFromLogging = !hasNew && (old == null || !old.has("debug")) && debugLoggingOn(root);
        Boolean runFromCapture = old != null && old.has(RUN_ID) ? null : captureOnStart(root);
        if (!hasOld && !debugFromLogging && runFromCapture == null) return false;
        JsonObject out = new JsonObject();
        for (Map.Entry<String, String> e : TABLE.entrySet()) {
            Boolean v = flag(old == null ? null : old.get(e.getKey()));
            if (v == null && DEBUG_ID.equals(e.getValue()) && debugFromLogging) v = true;
            if (v == null) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("enabled", v);
            out.add(e.getValue(), entry);
        }
        if (old != null) {
            for (Map.Entry<String, JsonElement> e : old.entrySet()) {
                if (!TABLE.containsKey(e.getKey())) out.add(e.getKey(), e.getValue());
            }
        }
        if (runFromCapture != null && !out.has(RUN_ID)) {
            JsonObject entry = new JsonObject();
            entry.addProperty("enabled", runFromCapture);
            out.add(RUN_ID, entry);
        }
        root.add("modules", out);
        return true;
    }

    private static Boolean flag(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) return null;
        return e.getAsBoolean();
    }

    private static Boolean captureOnStart(JsonObject root) {
        JsonElement c = root.get("capture");
        if (c == null || !c.isJsonObject()) return null;
        return flag(c.getAsJsonObject().get("captureOnStart"));
    }

    private static boolean debugLoggingOn(JsonObject root) {
        JsonElement c = root.get("capture");
        if (c == null || !c.isJsonObject()) return false;
        return Boolean.TRUE.equals(flag(c.getAsJsonObject().get("debugLogging")));
    }
}
