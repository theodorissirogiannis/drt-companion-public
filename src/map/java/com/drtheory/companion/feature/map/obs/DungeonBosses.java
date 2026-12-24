package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.text.Strip;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The fixed fight spots of a dungeon's bosses ({@code assets/drtcompanion/map/dungeon_bosses.json}, keyed by the map key
 * {@code dungeon-<slug>}). Some bosses talk (Rihker, Mistress Sibyl) and so appear at several spots before the fight; for a dungeon in this table
 * their sightings are not recorded, areas recorded earlier are dropped on load, and the map draws each boss once at its fight spot. Pure.
 */
public final class DungeonBosses {

    public record Boss(String name, List<String> match, int tier, int x, int y, int z) {}

    private static Map<String, List<Boss>> table;

    /** The bundled table (read once). */
    private static synchronized Map<String, List<Boss>> table() {
        if (table == null) {
            table = BundledJson.read("/assets/drtcompanion/map/dungeon_bosses.json", DungeonBosses::parse, Map.of());
        }
        return table;
    }

    /** Parses a table; a malformed boss entry is skipped. */
    public static Map<String, List<Boss>> parse(String json) {
        Map<String, List<Boss>> out = new LinkedHashMap<>();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (!e.getValue().isJsonArray()) continue; // "_comment"
            List<Boss> l = new ArrayList<>();
            for (JsonElement be : (JsonArray) e.getValue()) {
                try {
                    JsonObject b = be.getAsJsonObject();
                    List<String> match = new ArrayList<>();
                    if (b.has("match"))
                        for (JsonElement m : b.getAsJsonArray("match"))
                            match.add(m.getAsString().toLowerCase(Locale.ROOT));
                    String name = b.get("name").getAsString();
                    if (match.isEmpty()) match.add(name.toLowerCase(Locale.ROOT));
                    l.add(new Boss(
                            name,
                            match,
                            b.has("tier") ? b.get("tier").getAsInt() : 0,
                            b.get("x").getAsInt(),
                            b.get("y").getAsInt(),
                            b.get("z").getAsInt()));
                } catch (RuntimeException err) {
                    Failures.skipped("DungeonBosses.parse", err);
                    // skipped
                }
            }
            if (!l.isEmpty()) out.put(e.getKey(), l);
        }
        return out;
    }

    /** The world's bosses with a fixed spot (empty for any other world). */
    public static List<Boss> of(String world) {
        return of(table(), world);
    }

    public static List<Boss> of(Map<String, List<Boss>> t, String world) {
        List<Boss> l = world == null ? null : t.get(world);
        return l == null ? List.of() : l;
    }

    /** Whether {@code name} (a mob name or base name, colour codes allowed) is one of the world's fixed bosses. */
    public static boolean isFixedBoss(String world, String name) {
        return find(table(), world, name) != null;
    }

    public static Boss find(Map<String, List<Boss>> t, String world, String name) {
        if (name == null || name.isEmpty()) return null;
        List<Boss> l = of(t, world);
        if (l.isEmpty()) return null;
        String n = Strip.strip(name).toLowerCase(Locale.ROOT);
        for (Boss b : l) for (String m : b.match()) if (n.contains(m)) return b;
        return null;
    }

    /** One synthetic named-elite area for a boss at its fight spot (negative id: never saved, never merged). */
    public static SpawnArea area(Boss b, int index) {
        SpawnArea a = new SpawnArea(-(index + 1), b.name(), b.tier(), true, b.x(), b.y(), b.z());
        a.names.put(b.name(), 1);
        a.peakAlive = 1;
        return a;
    }

    private DungeonBosses() {}
}
