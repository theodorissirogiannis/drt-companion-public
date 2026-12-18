package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The known Miscellaneous loot chests: the few chests that give a one-off reward (a Writable Book) instead of tiered loot. The list
 * is the bundled file {@code assets/drtcompanion/map/misc_chests.json}: {@code {"radius": 1, "<world>": [{"x":..,"y":..,"z":..,"note":".."}]}};
 * add a chest by adding a line there. A chest within {@code radius} blocks (each axis) of a listed spot is Miscellaneous whatever particle
 * types it ({@link ChestSet#reclassifyMisc}). Pure (no Minecraft types).
 */
public final class MiscChests {

    public static final String RESOURCE = "/assets/drtcompanion/map/misc_chests.json";
    public static final int DEFAULT_RADIUS = 1;

    private record Spot(int x, int y, int z) {}

    private final int radius;
    private final Map<String, List<Spot>> byWorld;

    private MiscChests(int radius, Map<String, List<Spot>> byWorld) {
        this.radius = radius;
        this.byWorld = byWorld;
    }

    /** Reads the list's JSON; a damaged or unexpected file gives an empty list. */
    public static MiscChests parse(String json) {
        Map<String, List<Spot>> m = new HashMap<>();
        int radius = DEFAULT_RADIUS;
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (e.getKey().equals("radius")) {
                    radius = Math.max(0, Math.min(4, e.getValue().getAsInt()));
                } else if (e.getValue().isJsonArray()) {
                    List<Spot> l = new ArrayList<>();
                    for (JsonElement s : (JsonArray) e.getValue()) {
                        JsonObject j = s.getAsJsonObject();
                        l.add(new Spot(
                                j.get("x").getAsInt(),
                                j.get("y").getAsInt(),
                                j.get("z").getAsInt()));
                    }
                    m.put(e.getKey(), l);
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("MiscChests.parse", err);
            // an empty list: no chest is Miscellaneous by position
        }
        return new MiscChests(radius, m);
    }

    private static volatile MiscChests bundled;

    /** The bundled list (read once). */
    public static MiscChests bundled() {
        MiscChests b = bundled;
        if (b == null) {
            bundled = b = parse(BundledJson.text(RESOURCE, "{}"));
        }
        return b;
    }

    /** Whether a chest block at the position of that world is a listed Miscellaneous chest. */
    public boolean contains(String world, int x, int y, int z) {
        List<Spot> l = byWorld.get(world);
        if (l == null) return false;
        for (Spot s : l)
            if (Math.abs(s.x - x) <= radius && Math.abs(s.y - y) <= radius && Math.abs(s.z - z) <= radius) return true;
        return false;
    }

    public int size(String world) {
        List<Spot> l = byWorld.get(world);
        return l == null ? 0 : l.size();
    }
}
