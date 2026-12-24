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
 * 3.2.0: the toasts switch ({@code ui.hudToasts}) became the Notifications module's switch. A file with it off and no
 * Notifications entry gets {@code modules."drtcompanion:notifications": {"enabled": false}}; a file with it on needs
 * nothing (the module is on by default). The old key stays (an older jar reads it, this one does not). Running again
 * changes nothing.
 */
public final class NotificationsStep implements MigrationStep {

    private static final String MODULE_ID = "drtcompanion:notifications";

    @Override
    public String id() {
        return "drtcompanion:core/notifications";
    }

    @Override
    public String description() {
        return "the toasts switch became the Notifications module's switch";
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
        ctx.log().info("notifications: the toasts switch carried over to the module");
    }

    /** Converts {@code root} in place; false when there was nothing to do. */
    static boolean convert(JsonObject root) {
        JsonElement ui = root.get("ui");
        if (ui == null || !ui.isJsonObject()) return false;
        JsonElement toasts = ui.getAsJsonObject().get("hudToasts");
        if (toasts == null
                || !toasts.isJsonPrimitive()
                || !toasts.getAsJsonPrimitive().isBoolean()
                || toasts.getAsBoolean()) return false;
        JsonElement modules = root.get("modules");
        if (modules == null) {
            modules = new JsonObject();
            root.add("modules", modules);
        }
        if (!modules.isJsonObject() || modules.getAsJsonObject().has(MODULE_ID)) return false;
        JsonObject entry = new JsonObject();
        entry.addProperty("enabled", false);
        modules.getAsJsonObject().add(MODULE_ID, entry);
        return true;
    }
}
