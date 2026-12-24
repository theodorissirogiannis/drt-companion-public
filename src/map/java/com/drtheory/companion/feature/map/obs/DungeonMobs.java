package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.text.Strip;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mobs a dungeon's map does not record ({@code assets/drtcompanion/map/dungeon_mobs.json}, keyed by the map key {@code dungeon-<slug>}): the
 * dungeon does not count them (the Towers' Void Rats). Matching is a lower-case "contains" on the mob's name or base, like {@link DungeonBosses}.
 * Map only: run kill counting does not read this. Pure.
 */
public final class DungeonMobs {

    private static Map<String, List<String>> table;

    private static synchronized Map<String, List<String>> table() {
        if (table == null) {
            table = BundledJson.read("/assets/drtcompanion/map/dungeon_mobs.json", DungeonMobs::parse, Map.of());
        }
        return table;
    }

    /** Parses a table: map key to its lower-case ignore parts; a malformed entry is skipped. */
    public static Map<String, List<String>> parse(String json) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e :
                JsonParser.parseString(json).getAsJsonObject().entrySet()) {
            try {
                if (!e.getValue().isJsonObject()) continue; // "_comment"
                JsonObject o = e.getValue().getAsJsonObject();
                List<String> l = new ArrayList<>();
                if (o.has("ignore"))
                    for (JsonElement m : o.getAsJsonArray("ignore"))
                        if (!m.getAsString().isBlank())
                            l.add(m.getAsString().trim().toLowerCase(Locale.ROOT));
                if (!l.isEmpty()) out.put(e.getKey(), l);
            } catch (RuntimeException err) {
                Failures.skipped("DungeonMobs.parse", err);
                // skipped
            }
        }
        return out;
    }

    /** Whether the world's map ignores a mob of this name (a full or base name; colour codes allowed). */
    public static boolean ignored(String world, String name) {
        return ignored(table(), world, name);
    }

    public static boolean ignored(Map<String, List<String>> t, String world, String name) {
        List<String> l = world == null || name == null || name.isEmpty() ? null : t.get(world);
        if (l == null) return false;
        String n = Strip.strip(name).toLowerCase(Locale.ROOT);
        for (String m : l) if (n.contains(m)) return true;
        return false;
    }

    /** Whether the world has any ignored mob. */
    public static boolean any(String world) {
        return world != null && table().containsKey(world);
    }

    private DungeonMobs() {}
}
