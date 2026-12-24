package com.drtheory.companion.core.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The module switches of config/drtcompanion.json by module id ({@code modules.<id>.enabled}): the official ones are
 * the {@link Settings} MODULE_* entries, any other module (a third party's) has an entry once the player turns it off or on.
 * A missing or malformed entry is the module's default.
 */
public final class ModuleSwitches {

    private ModuleSwitches() {}

    /**
     * Whether the module {@code id} is switched on now: false while the session holds it off ({@link ModuleOverlay}), else
     * {@link #persisted}.
     */
    public static boolean enabled(String id, boolean def) {
        return !ModuleOverlay.off(id) && persisted(id, def);
    }

    /** The switch as the file has it; {@code def} when it has no (readable) entry. */
    public static boolean persisted(String id, boolean def) {
        JsonObject modules = CompanionConfig.peek("modules");
        if (modules == null) return def;
        JsonElement e = modules.get(id);
        try {
            return e.getAsJsonObject().get("enabled").getAsBoolean();
        } catch (RuntimeException missingOrMalformed) {
            return def;
        }
    }

    /** Sets and saves the switch of {@code id}. */
    public static void set(String id, boolean on) {
        for (Setting<?> s : Settings.all()) {
            if (s.category().equals("modules") && s.key().equals(id)) {
                @SuppressWarnings("unchecked")
                Setting<Boolean> sw = (Setting<Boolean>) s;
                CompanionConfig.update(sw, on);
                return;
            }
        }
        JsonObject entry = new JsonObject();
        entry.addProperty("enabled", on);
        CompanionConfig.cat("modules").add(id, entry);
        CompanionConfig.save();
    }
}
