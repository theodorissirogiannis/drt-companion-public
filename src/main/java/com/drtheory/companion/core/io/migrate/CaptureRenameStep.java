package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Map;

/**
 * 3.2.0: the Runs module is the Capture module ({@code drtcompanion:run} became {@code drtcompanion:capture}). The interim 3.2.0
 * test jars wrote the old names; a 3.1.x install never has them (the earlier steps write the new ones). Both changes are
 * idempotent:
 *
 * <ul>
 *   <li>Data: the folder {@code run/} moves to {@code capture/} when {@code capture/} is absent or empty. When both hold files
 *       the step refuses to merge: it logs it and leaves both, and the mod keeps reading {@code capture/}.
 *   <li>Config: the section {@code run} becomes {@code capture} (a key of {@code run} wins over the same key of an older {@code
 *       capture} section), and every config key or string value that names the module id ({@code modules."drtcompanion:run"},
 *       a HUD layout key {@code drtcompanion:run/stats}) names the new id.
 * </ul>
 */
public final class CaptureRenameStep implements MigrationStep {

    private static final String NS = "drtcompanion:";
    private static final String OLD_ID = NS + "run";
    private static final String NEW_ID = NS + "capture";

    @Override
    public String id() {
        return "drtcompanion:core/capture-rename";
    }

    @Override
    public String description() {
        return "the Runs module is the Capture module (folder run/ -> capture/, config names)";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        moveFolder(ctx);
        convertConfig(ctx);
    }

    private static boolean hasFiles(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return false;
        try (var walk = Files.walk(dir)) {
            return walk.anyMatch(p -> Files.isRegularFile(p)
                    && !p.getFileName().toString().equals(com.drtheory.companion.core.io.DataLayout.MOVED_MARKER));
        }
    }

    private static void moveFolder(Context ctx) throws IOException {
        Path from = new File(ctx.dataDir(), "run").toPath();
        if (!Files.isDirectory(from)) return;
        Path to = new File(ctx.dataDir(), "capture").toPath();
        if (hasFiles(from) && hasFiles(to)) {
            ctx.log().warn("capture-rename: both run/ and capture/ hold files; nothing moved, capture/ is read");
            return;
        }
        if (Files.isDirectory(to)) {
            // only empty folders (and the moved marker) are there: clear them so the rename can take the place
            try (var walk = Files.walk(to)) {
                for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        ctx.log().info("capture-rename: run/ moved to capture/");
    }

    private static void convertConfig(Context ctx) throws IOException {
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
        ctx.log().info("capture-rename: the run section and module id carried over to capture");
    }

    /** Converts {@code root} in place; false when there was nothing to do. */
    static boolean convert(JsonObject root) {
        boolean changed = false;
        JsonElement run = root.get("run");
        if (run != null && run.isJsonObject()) {
            JsonElement cap = root.get("capture");
            if (cap == null || !cap.isJsonObject()) {
                cap = new JsonObject();
                root.add("capture", cap);
            }
            for (Map.Entry<String, JsonElement> e : run.getAsJsonObject().entrySet())
                cap.getAsJsonObject().add(e.getKey(), e.getValue());
            root.remove("run");
            changed = true;
        }
        return renameIds(root) || changed;
    }

    private static String renamed(String s) {
        if (s.equals(OLD_ID) || s.startsWith(OLD_ID + "/")) return NEW_ID + s.substring(OLD_ID.length());
        return s;
    }

    private static boolean renameIds(JsonElement el) {
        boolean changed = false;
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            for (String k : new ArrayList<>(o.keySet())) {
                JsonElement v = o.get(k);
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    String n = renamed(v.getAsString());
                    if (!n.equals(v.getAsString())) {
                        o.addProperty(k, n);
                        changed = true;
                    }
                } else {
                    changed |= renameIds(v);
                }
                String nk = renamed(k);
                if (!nk.equals(k)) {
                    JsonElement moved = o.remove(k);
                    if (!o.has(nk)) o.add(nk, moved);
                    changed = true;
                }
            }
        } else if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) {
                JsonElement v = a.get(i);
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                    String n = renamed(v.getAsString());
                    if (!n.equals(v.getAsString())) {
                        a.set(i, new com.google.gson.JsonPrimitive(n));
                        changed = true;
                    }
                } else {
                    changed |= renameIds(v);
                }
            }
        }
        return changed;
    }
}
