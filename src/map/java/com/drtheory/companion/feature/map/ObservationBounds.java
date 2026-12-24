package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;

/**
 * Keeps the rows of an observation file that lie outside their world out of an exported pack ({@link MapWorld#contains}): the chest, NPC and vault-key files,
 * the two that record positions of things far from the player. A file with no stray row comes back byte for byte (same array); anything unreadable
 * is passed through unchanged. Pure.
 */
public final class ObservationBounds {

    /** The file's bytes for {@code world}, without the rows outside it. */
    public static byte[] filter(String world, String fileName, byte[] data) {
        String key = "chests.json".equals(fileName)
                ? "chests"
                : "npcs.json".equals(fileName) ? "npcs" : "vault_keys.json".equals(fileName) ? "vaults" : null;
        if (key == null || data == null) return data;
        try {
            JsonObject o = JsonParser.parseString(new String(data, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (!o.has(key)) return data;
            JsonArray in = o.getAsJsonArray(key), out = new JsonArray();
            for (JsonElement e : in) {
                JsonObject j = e.getAsJsonObject();
                if (MapWorld.contains(
                        world, j.get("x").getAsDouble(), j.get("z").getAsDouble())) out.add(e);
            }
            if (out.size() == in.size()) return data;
            o.add(key, out);
            return o.toString().getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private ObservationBounds() {}
}
