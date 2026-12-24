package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The layer the map's and the minimap's Auto mode shows per world, from the bundled table {@code assets/drtcompanion/map/auto_layers.json}
 * (the default layers: Avalon City Caves, Frostspire Peak Y 16-31, Cyrennica Sewers (conquest) Caves, Bandit Trove Caves, Varenglade Y 64-79 with a box where it is 16-31, Infernal Abyss
 * Y 144-159; a world that is not listed keeps the usual Auto, {@link MapLayers#autoLayer}). A world has one default layer and optional boxes with their own;
 * the {@link Picker} decides by the player's position, with a margin so the switch at a box's edge does not flicker. A manual layer choice never gets here.
 * A broken entry is skipped, never an error. Pure.
 */
public final class AutoLayers {

    /** A box (inclusive corners, any order in the file) with its own layer. */
    public record Box(int x0, int y0, int z0, int x1, int y1, int z1, String layer) {
        boolean contains(double x, double y, double z, double grow) {
            return x >= x0 - grow
                    && x < x1 + 1 + grow
                    && y >= y0 - grow
                    && y < y1 + 1 + grow
                    && z >= z0 - grow
                    && z < z1 + 1 + grow;
        }
    }

    public record Entry(String layer, List<Box> boxes) {}

    public record Table(Map<String, Entry> worlds, int margin) {
        public boolean has(String world) {
            return worlds.containsKey(world);
        }

        public static final Table EMPTY = new Table(Map.of(), 2);
    }

    private static volatile Table bundled;

    /** The bundled table (read once). */
    public static Table bundled() {
        Table t = bundled;
        if (t == null) {
            t = BundledJson.read("/assets/drtcompanion/map/auto_layers.json", AutoLayers::parse, Table.EMPTY);
            bundled = t;
        }
        return t;
    }

    public static Table parse(String json) {
        Map<String, Entry> out = new HashMap<>();
        int margin = 2;
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (o.has("margin") && o.get("margin").isJsonPrimitive())
                margin = Math.max(0, o.get("margin").getAsInt());
            JsonObject ws = o.has("worlds") ? o.getAsJsonObject("worlds") : new JsonObject();
            for (Map.Entry<String, JsonElement> e : ws.entrySet()) {
                try {
                    JsonObject w = e.getValue().getAsJsonObject();
                    String layer = layer(w);
                    if (layer == null) continue;
                    List<Box> boxes = new ArrayList<>();
                    if (w.has("boxes"))
                        for (JsonElement b : w.getAsJsonArray("boxes")) {
                            try {
                                boxes.add(box(b.getAsJsonObject()));
                            } catch (RuntimeException err) {
                                Failures.skipped("AutoLayers.parse", err);
                                // a broken box is skipped
                            }
                        }
                    boxes.removeIf(Objects::isNull);
                    out.put(e.getKey(), new Entry(layer, List.copyOf(boxes)));
                } catch (RuntimeException err) {
                    Failures.skipped("AutoLayers.parse#2", err);
                    // a broken world entry is skipped
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("AutoLayers.parse#3", err);
            // an unreadable file: no table
        }
        return new Table(Map.copyOf(out), margin);
    }

    private static String layer(JsonObject o) {
        if (!o.has("layer")) return null;
        String l = o.get("layer").getAsString();
        return MapLayers.SURFACE.equals(l) || MapLayers.CAVE.equals(l) || MapLayers.bandNumber(l) != null ? l : null;
    }

    private static Box box(JsonObject o) {
        String layer = layer(o);
        JsonArray a = o.getAsJsonArray("min"), b = o.getAsJsonArray("max");
        if (layer == null || a.size() != 3 || b.size() != 3) return null;
        int[] lo = new int[3], hi = new int[3];
        for (int i = 0; i < 3; i++) {
            int p = a.get(i).getAsInt(), q = b.get(i).getAsInt();
            lo[i] = Math.min(p, q);
            hi[i] = Math.max(p, q);
        }
        return new Box(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], layer);
    }

    /**
     * The default layer for the world at the player's spot, or null when the world is not in the table (usual Auto). {@code available} are the layers that
     * have tiles: a default without tiles is not used (null), so Auto never shows an empty map for a layer nobody has scanned yet.
     * Keeps which box the player is in, so create one per viewer (the big map, the minimap).
     */
    public static final class Picker {
        private final Table table;
        private String boxWorld;
        private int box = -1;

        public Picker(Table table) {
            this.table = table;
        }

        public Picker() {
            this(bundled());
        }

        /** Whether Auto has a default for the world. */
        public boolean has(String world) {
            return world != null && table.has(world);
        }

        /**
         * @param hasPos whether the player is in {@code world} now (else only the world's own default applies, e.g. a dungeon seen from afar)
         */
        public String pick(String world, boolean hasPos, double x, double y, double z, Collection<String> available) {
            if (!has(world)) return null;
            Entry e = table.worlds().get(world);
            if (!world.equals(boxWorld)) {
                boxWorld = world;
                box = -1;
            }
            if (!hasPos) {
                box = -1;
            } else {
                if (box >= 0 && (box >= e.boxes().size() || !e.boxes().get(box).contains(x, y, z, table.margin())))
                    box = -1; // left it: only beyond the margin
                if (box < 0)
                    for (int i = 0; i < e.boxes().size(); i++)
                        if (e.boxes().get(i).contains(x, y, z, 0)) {
                            box = i;
                            break;
                        }
            }
            if (box >= 0 && available.contains(e.boxes().get(box).layer()))
                return e.boxes().get(box).layer();
            return available.contains(e.layer()) ? e.layer() : null;
        }
    }

    private AutoLayers() {}
}
