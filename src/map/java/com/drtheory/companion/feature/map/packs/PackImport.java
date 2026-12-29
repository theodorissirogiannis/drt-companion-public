package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * {@code drt-companion/map/pack-import.json}: the map pack the mod last imported (loaded from {@code config/drt-map-pack.zip}), written
 * when a pack with another version or creation time is loaded: {@code {"version":1,"packVersion":"...","created":"...","modVersion":"...","importedAt":...}}.
 * {@code packVersion} is empty for a pack of an older build. The notice names it when the pack goes missing. Pure apart from the file.
 */
public record PackImport(String packVersion, String created, String modVersion, long importedAt) {

    public static final Schema SCHEMA = Schema.of(1);

    /** The record of the pack {@code meta} (null for a pack without a {@code pack.json}), imported at {@code now}. */
    public static PackImport of(PackMeta meta, long now) {
        return meta == null
                ? new PackImport("", "", "", now)
                : new PackImport(meta.packVersion(), meta.created(), meta.modVersion(), now);
    }

    /** Whether {@code other} is the same pack (version and creation time; the import time does not count). */
    public boolean samePack(PackImport other) {
        return other != null && packVersion.equals(other.packVersion) && created.equals(other.created);
    }

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty(Schema.KEY, SCHEMA.current());
        o.addProperty("packVersion", packVersion);
        o.addProperty("created", created);
        o.addProperty("modVersion", modVersion);
        o.addProperty("importedAt", importedAt);
        return Gsons.PRETTY.toJson(o);
    }

    /** The record in {@code json}, or null when it is not one. */
    public static PackImport fromJson(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            return new PackImport(
                    str(o, "packVersion"),
                    str(o, "created"),
                    str(o, "modVersion"),
                    o.has("importedAt") ? o.get("importedAt").getAsLong() : 0L);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    /** The record in {@code file}, or null when there is none or it is unreadable. */
    public static PackImport read(Path file) {
        try {
            return file != null && Files.isRegularFile(file)
                    ? fromJson(Files.readString(file, StandardCharsets.UTF_8))
                    : null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Records an import of {@code meta} in {@code file} unless that pack is already the recorded one; returns whether it wrote. */
    public static boolean record(Path file, PackMeta meta, long now) {
        if (file == null) return false;
        PackImport fresh = of(meta, now);
        if (fresh.samePack(read(file))) return false;
        return AtomicFiles.tryWrite(new File(file.toString()), fresh.toJson());
    }
}
