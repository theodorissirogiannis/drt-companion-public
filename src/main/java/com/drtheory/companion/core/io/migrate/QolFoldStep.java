package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 3.2.0: the Death module became a part of the QoL module. Two changes, both idempotent:
 *
 * <ul>
 *   <li>Data: what the interim 3.2.0 layout kept in {@code death/} ({@code deaths.json}) moves to {@code qol/}, with the
 *       rules of {@link HudFoldStep}: a file that is already there is kept, a different copy stays beside it as {@code
 *       <name>.from-death}. A 3.1.x install has nothing to move: the data-layout step already puts the file in {@code qol/}.
 *   <li>Config: a module switch {@code modules.drtcompanion:death} that was off turns the feature it gated off ({@code
 *       death.deathMessages}); then the entry is removed (the module no longer exists). The map's death waypoint was never
 *       gated by it.
 * </ul>
 */
public final class QolFoldStep implements MigrationStep {

    private static final String KEY = "drtcompanion:" + "death";

    @Override
    public String id() {
        return "drtcompanion:core/qol-fold";
    }

    @Override
    public String description() {
        return "the death module became a part of the QoL module";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        HudFoldStep.moveData(ctx, "death", DataLayout.QOL);
        convertConfig(ctx);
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
        ctx.log().info("qol-fold: the death module switch carried over to the death messages setting");
    }

    /** Converts {@code root} in place; false when there was nothing to do. */
    static boolean convert(JsonObject root) {
        JsonElement modules = root.get("modules");
        if (modules == null || !modules.isJsonObject()) return false;
        JsonObject mods = modules.getAsJsonObject();
        JsonElement entry = mods.remove(KEY);
        if (entry == null) return false;
        if (isOff(entry)) {
            JsonElement sec = root.get("death");
            if (sec == null || !sec.isJsonObject()) {
                sec = new JsonObject();
                root.add("death", sec);
            }
            sec.getAsJsonObject().addProperty("deathMessages", false);
        }
        return true;
    }

    private static boolean isOff(JsonElement entry) {
        if (!entry.isJsonObject()) return false;
        JsonElement en = entry.getAsJsonObject().get("enabled");
        return en != null && en.isJsonPrimitive() && en.getAsJsonPrimitive().isBoolean() && !en.getAsBoolean();
    }
}
